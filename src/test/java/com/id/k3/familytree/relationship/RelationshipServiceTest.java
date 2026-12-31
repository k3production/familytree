package com.id.k3.familytree.relationship;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.approval.ApprovalPolicyService;
import com.id.k3.familytree.approval.ChangeRequestSubmissionService;
import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.person.PersonService;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.person.PiiVisibility;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.relationship.dto.CreateParentChildRequest;
import com.id.k3.familytree.relationship.dto.CreatePartnershipRequest;
import com.id.k3.familytree.relationship.dto.ParentChildResponse;
import com.id.k3.familytree.relationship.dto.PartnershipResponse;
import com.id.k3.familytree.relationship.dto.UpdatePartnershipRequest;
import com.id.k3.familytree.security.FamilyContextService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RelationshipServiceTest {

    @Mock
    private ParentChildRelationshipRepository parentChildRepository;

    @Mock
    private PartnershipRelationshipRepository partnershipRepository;

    @Mock
    private PersonRepository personRepository;

    @Mock
    private PersonService personService;

    @Mock
    private FamilyContextService familyContextService;

    @Mock
    private ApprovalPolicyService approvalPolicyService;

    @Mock
    private ChangeRequestSubmissionService changeRequestSubmissionService;

    private RelationshipService relationshipService;

    @BeforeEach
    void setUp() {
        lenient().when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        lenient().when(approvalPolicyService.requiresApprovalForParentChildCreate(any(), any())).thenReturn(false);
        lenient().when(approvalPolicyService.requiresApprovalForPartnershipCreate(any(), any())).thenReturn(false);
        lenient().when(approvalPolicyService.requiresApprovalForRelationshipMutation(any(), any())).thenReturn(false);
        RelationshipMapper mapper = Mappers.getMapper(RelationshipMapper.class);
        relationshipService = new RelationshipService(
                parentChildRepository,
                partnershipRepository,
                personRepository,
                personService,
                mapper,
                familyContextService,
                approvalPolicyService,
                changeRequestSubmissionService);
    }

    @Test
    void createParentChildAllowsMultipleParentsAndSavesEdge() {
        Person thirdParent = person(3L, "Adoptive Parent");
        Person child = person(10L, "Child");

        when(personRepository.findByIdAndFamilyId(3L, 1L)).thenReturn(Optional.of(thirdParent));
        when(personRepository.findByIdAndFamilyId(10L, 1L)).thenReturn(Optional.of(child));
        when(parentChildRepository.existsByParentIdAndChildId(3L, 10L)).thenReturn(false);
        when(parentChildRepository.findParentIdsByChildIdIn(List.of(3L))).thenReturn(List.of());
        when(parentChildRepository.save(any(ParentChildRelationship.class))).thenAnswer(invocation -> {
            ParentChildRelationship saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 50L);
            return saved;
        });

        MutationOutcome<ParentChildResponse> outcome =
                relationshipService.createParentChild(new CreateParentChildRequest(3L, 10L));
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        ParentChildResponse response = ((MutationOutcome.Applied<ParentChildResponse>) outcome).result();

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.parentId()).isEqualTo(3L);
        assertThat(response.childId()).isEqualTo(10L);
    }

    @Test
    void createParentChildRejectsSelfParentingAndDuplicateAndCycles() {
        CreateParentChildRequest selfParentRequest = new CreateParentChildRequest(1L, 1L);
        assertThatThrownBy(() -> relationshipService.createParentChild(selfParentRequest))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("own parent");

        Person grandparent = person(1L, "Grandparent");
        Person grandchild = person(3L, "Grandchild");
        when(personRepository.findByIdAndFamilyId(3L, 1L)).thenReturn(Optional.of(grandchild));
        when(personRepository.findByIdAndFamilyId(1L, 1L)).thenReturn(Optional.of(grandparent));
        when(parentChildRepository.existsByParentIdAndChildId(3L, 1L)).thenReturn(false);
        when(parentChildRepository.findParentIdsByChildIdIn(List.of(3L))).thenReturn(List.of(2L));
        when(parentChildRepository.findParentIdsByChildIdIn(List.of(2L))).thenReturn(List.of(1L));

        CreateParentChildRequest cyclicRequest = new CreateParentChildRequest(3L, 1L);
        assertThatThrownBy(() -> relationshipService.createParentChild(cyclicRequest))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("cycle");
        verify(parentChildRepository, never()).save(any());

        when(parentChildRepository.existsByParentIdAndChildId(3L, 1L)).thenReturn(true);
        assertThatThrownBy(() -> relationshipService.createParentChild(cyclicRequest))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void createPartnershipNormalizesOrderingAndValidatesDates() {
        Person p1 = person(1L, "Person One");
        Person p2 = person(2L, "Person Two");

        when(personRepository.findByIdAndFamilyId(2L, 1L)).thenReturn(Optional.of(p2));
        when(personRepository.findByIdAndFamilyId(1L, 1L)).thenReturn(Optional.of(p1));
        when(partnershipRepository.existsByPersonAIdAndPersonBId(1L, 2L)).thenReturn(false);
        when(partnershipRepository.save(any(PartnershipRelationship.class))).thenAnswer(invocation -> {
            PartnershipRelationship saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 77L);
            return saved;
        });

        MutationOutcome<PartnershipResponse> outcome = relationshipService.createPartnership(
                new CreatePartnershipRequest(2L, 1L, PartnershipStatus.SPOUSE, LocalDate.of(2010, 5, 1), null));
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        PartnershipResponse response = ((MutationOutcome.Applied<PartnershipResponse>) outcome).result();

        assertThat(response.id()).isEqualTo(77L);
        assertThat(response.personAId()).isEqualTo(1L);
        assertThat(response.personBId()).isEqualTo(2L);
        assertThat(response.status()).isEqualTo(PartnershipStatus.SPOUSE);

        CreatePartnershipRequest invalidDateRangeRequest = new CreatePartnershipRequest(
                1L, 2L, PartnershipStatus.EX_SPOUSE, LocalDate.of(2020, 1, 1), LocalDate.of(2019, 1, 1));
        assertThatThrownBy(() -> relationshipService.createPartnership(invalidDateRangeRequest))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("startDate");
    }

    @Test
    void updatePartnershipTransitionsToExSpouse() {
        Person p1 = person(1L, "Person One");
        Person p2 = person(2L, "Person Two");
        PartnershipRelationship existing =
                new PartnershipRelationship(p1, p2, PartnershipStatus.SPOUSE, LocalDate.of(2010, 1, 1), null);
        ReflectionTestUtils.setField(existing, "id", 88L);

        when(partnershipRepository.findByIdAndPersonAFamilyId(88L, 1L)).thenReturn(Optional.of(existing));
        when(partnershipRepository.save(existing)).thenReturn(existing);

        MutationOutcome<PartnershipResponse> outcome = relationshipService.updatePartnership(
                88L,
                new UpdatePartnershipRequest(
                        PartnershipStatus.EX_SPOUSE, LocalDate.of(2010, 1, 1), LocalDate.of(2022, 6, 1)));
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        PartnershipResponse updated = ((MutationOutcome.Applied<PartnershipResponse>) outcome).result();

        assertThat(updated.status()).isEqualTo(PartnershipStatus.EX_SPOUSE);
        assertThat(updated.endDate()).isEqualTo(LocalDate.of(2022, 6, 1));
    }

    @Test
    void getSiblingsReturnsHydratedResponses() {
        PersonResponse sibling = new PersonResponse(
                11L, "Sibling", "1985-01-01", null, "Denpasar", PersonSex.F, null, null, PiiVisibility.MASKED, List.of(), List.of());

        when(personRepository.existsByIdAndFamilyId(10L, 1L)).thenReturn(true);
        when(parentChildRepository.findParentIdsByChildIdIn(List.of(10L))).thenReturn(List.of(1L, 2L));
        when(parentChildRepository.findSiblingIds(List.of(1L, 2L), 10L)).thenReturn(List.of(11L));
        when(personService.getAllByIds(List.of(11L))).thenReturn(List.of(sibling));

        List<PersonResponse> siblings = relationshipService.getSiblings(10L);

        assertThat(siblings).containsExactly(sibling);
    }

    @Test
    void deleteThrowsNotFoundWhenMissing() {
        when(parentChildRepository.findByIdAndParentFamilyId(99L, 1L)).thenReturn(Optional.empty());
        when(partnershipRepository.findByIdAndPersonAFamilyId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> relationshipService.deleteParentChild(99L))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> relationshipService.deletePartnership(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Person person(Long id, String name) {
        Person p = new Person(name, "1980-01-01", "Denpasar", PersonSex.M, null, null);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }
}
