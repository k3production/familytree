package com.id.k3.familytree.relationship;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.person.PiiVisibility;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
class RelationshipRepositoryTest {

    @Autowired
    private FamilyRepository familyRepository;

    @Autowired
    private PersonRepository personRepository;

    @Autowired
    private ParentChildRelationshipRepository parentChildRepository;

    @Autowired
    private PartnershipRelationshipRepository partnershipRepository;

    private Person parent1;
    private Person parent2;
    private Person child1;
    private Person child2;
    private Person spouseOfChild1;

    @BeforeEach
    void setUp() {
        Long familyId = familyRepository.save(new Family("Test Family", null)).getId();
        parent1 = personRepository.save(
                new Person(familyId, "Parent One", "1950-01-01", null, "Denpasar", PersonSex.M, null, null, PiiVisibility.MASKED));
        parent2 = personRepository.save(
                new Person(familyId, "Parent Two", "1952-02-02", null, "Denpasar", PersonSex.F, null, null, PiiVisibility.MASKED));
        child1 = personRepository.save(
                new Person(familyId, "Child One", "1980-03-03", null, "Denpasar", PersonSex.M, null, null, PiiVisibility.MASKED));
        child2 = personRepository.save(
                new Person(familyId, "Child Two", "1983-04-04", null, "Denpasar", PersonSex.F, null, null, PiiVisibility.MASKED));
        spouseOfChild1 = personRepository.save(
                new Person(familyId, "Spouse One", "1982-05-05", null, "Denpasar", PersonSex.F, null, null, PiiVisibility.MASKED));

        parentChildRepository.saveAll(List.of(
                new ParentChildRelationship(parent1, child1),
                new ParentChildRelationship(parent2, child1),
                new ParentChildRelationship(parent1, child2),
                new ParentChildRelationship(parent2, child2)));

        partnershipRepository.saveAll(List.of(
                new PartnershipRelationship(parent1, parent2, PartnershipStatus.SPOUSE, LocalDate.of(1975, 1, 1), null),
                new PartnershipRelationship(
                        child1, spouseOfChild1, PartnershipStatus.EX_SPOUSE, LocalDate.of(2005, 1, 1), LocalDate.of(2015, 1, 1))));
    }

    @Test
    void queriesParentsChildrenSiblingsAndGraphEdges() {
        List<Long> parentIds = parentChildRepository.findParentIdsByChildIdIn(List.of(child1.getId()));
        assertThat(parentIds).containsExactlyInAnyOrder(parent1.getId(), parent2.getId());

        List<Long> siblingIds = parentChildRepository.findSiblingIds(parentIds, child1.getId());
        assertThat(siblingIds).containsExactly(child2.getId());

        List<ParentChildRelationship> edgesInSubgraph = parentChildRepository.findEdgesWithinPersonIds(
                Set.of(parent1.getId(), parent2.getId(), child1.getId()));
        assertThat(edgesInSubgraph).hasSize(2);

        List<PartnershipRelationship> partnershipsInvolvingChild1 =
                partnershipRepository.findAllInvolvingAnyPersonId(Set.of(child1.getId()));
        assertThat(partnershipsInvolvingChild1).hasSize(1);
        assertThat(partnershipsInvolvingChild1.get(0).getStatus()).isEqualTo(PartnershipStatus.EX_SPOUSE);

        List<PartnershipRelationship> partnershipsWithin = partnershipRepository.findEdgesWithinPersonIds(
                Set.of(parent1.getId(), parent2.getId(), child1.getId(), spouseOfChild1.getId()));
        assertThat(partnershipsWithin).hasSize(2);
    }
}
