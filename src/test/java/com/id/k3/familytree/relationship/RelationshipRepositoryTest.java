package com.id.k3.familytree.relationship;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.person.PersonSex;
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
        parent1 = personRepository.save(
                new Person("Parent One", LocalDate.of(1950, 1, 1), "Denpasar", PersonSex.M, null, null));
        parent2 = personRepository.save(
                new Person("Parent Two", LocalDate.of(1952, 2, 2), "Denpasar", PersonSex.F, null, null));
        child1 = personRepository.save(
                new Person("Child One", LocalDate.of(1980, 3, 3), "Denpasar", PersonSex.M, null, null));
        child2 = personRepository.save(
                new Person("Child Two", LocalDate.of(1983, 4, 4), "Denpasar", PersonSex.F, null, null));
        spouseOfChild1 = personRepository.save(
                new Person("Spouse One", LocalDate.of(1982, 5, 5), "Denpasar", PersonSex.F, null, null));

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
