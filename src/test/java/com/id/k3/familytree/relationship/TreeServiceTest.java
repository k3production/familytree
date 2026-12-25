package com.id.k3.familytree.relationship;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.TreeProperties;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.relationship.dto.FamilyTreeResponse;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.security.PiiMaskingService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TreeServiceTest {

    @Mock
    private PersonRepository personRepository;

    @Mock
    private ParentChildRelationshipRepository parentChildRepository;

    @Mock
    private PartnershipRelationshipRepository partnershipRepository;

    @Mock
    private PiiAuditLogger piiAuditLogger;

    @Mock
    private FamilyContextService familyContextService;

    private TreeService treeService;

    @BeforeEach
    void setUp() {
        lenient().when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        RelationshipMapper mapper = Mappers.getMapper(RelationshipMapper.class);
        TreeProperties properties = new TreeProperties(2, 2, 5);
        treeService = new TreeService(
                personRepository,
                parentChildRepository,
                partnershipRepository,
                mapper,
                properties,
                new PiiMaskingService(parentChildRepository, partnershipRepository),
                piiAuditLogger,
                familyContextService);
    }

    @Test
    void getFamilyTreeBuildsBoundedFlatGraphWithSpouseAndExSpouse() {
        Person parent = person(1L, "Parent", PersonSex.M);
        Person root = person(2L, "Root", PersonSex.M);
        Person exSpouse = person(3L, "Ex Spouse", PersonSex.F);
        Person child = person(4L, "Child", PersonSex.F);

        ParentChildRelationship parentToRoot = parentChild(10L, parent, root);
        ParentChildRelationship rootToChild = parentChild(11L, root, child);
        ParentChildRelationship exSpouseToChild = parentChild(12L, exSpouse, child);
        PartnershipRelationship rootAndEx =
                partnership(20L, root, exSpouse, PartnershipStatus.EX_SPOUSE);

        when(personRepository.findByIdAndFamilyId(2L, 1L)).thenReturn(Optional.of(root));
        when(parentChildRepository.findByChildIdInWithPersons(Set.of(2L))).thenReturn(List.of(parentToRoot));
        when(parentChildRepository.findByChildIdInWithPersons(Set.of(1L))).thenReturn(List.of());
        when(parentChildRepository.findByParentIdInWithPersons(Set.of(2L))).thenReturn(List.of(rootToChild));
        when(parentChildRepository.findByParentIdInWithPersons(Set.of(4L))).thenReturn(List.of());
        when(partnershipRepository.findAllInvolvingAnyPersonId(Set.of(2L, 1L, 4L)))
                .thenReturn(List.of(rootAndEx));
        when(parentChildRepository.findEdgesWithinPersonIds(anyCollection()))
                .thenReturn(List.of(parentToRoot, rootToChild, exSpouseToChild));
        when(partnershipRepository.findEdgesWithinPersonIds(anyCollection()))
                .thenReturn(List.of(rootAndEx));

        FamilyTreeResponse tree = treeService.getFamilyTree(2L, null, null);

        assertThat(tree.rootPersonId()).isEqualTo(2L);
        assertThat(tree.upDepth()).isEqualTo(2);
        assertThat(tree.downDepth()).isEqualTo(2);
        assertThat(tree.nodes())
                .extracting(PersonTreeNodeDto::id, PersonTreeNodeDto::generationOffset)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1L, -1),
                        org.assertj.core.groups.Tuple.tuple(2L, 0),
                        org.assertj.core.groups.Tuple.tuple(3L, 0),
                        org.assertj.core.groups.Tuple.tuple(4L, 1));
        assertThat(tree.parentChildEdges()).hasSize(3);
        assertThat(tree.partnershipEdges()).hasSize(1);
        assertThat(tree.partnershipEdges().get(0).status()).isEqualTo(PartnershipStatus.EX_SPOUSE);
    }

    @Test
    void getFamilyTreeValidatesDepthBoundsAndMissingRoot() {
        assertThatThrownBy(() -> treeService.getFamilyTree(1L, -1, 1))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("upDepth");

        assertThatThrownBy(() -> treeService.getFamilyTree(1L, 1, 6))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("downDepth");

        when(personRepository.findByIdAndFamilyId(99L, 1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> treeService.getFamilyTree(99L, 1, 1))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Person person(Long id, String name, PersonSex sex) {
        Person p = new Person(name, "1980-01-01", "Denpasar", sex, null, null);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private ParentChildRelationship parentChild(Long id, Person parent, Person child) {
        ParentChildRelationship edge = new ParentChildRelationship(parent, child);
        ReflectionTestUtils.setField(edge, "id", id);
        return edge;
    }

    private PartnershipRelationship partnership(Long id, Person a, Person b, PartnershipStatus status) {
        PartnershipRelationship edge = new PartnershipRelationship(a, b, status, null, null);
        ReflectionTestUtils.setField(edge, "id", id);
        return edge;
    }
}
