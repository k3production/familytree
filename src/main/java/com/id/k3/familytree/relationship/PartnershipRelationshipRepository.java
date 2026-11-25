package com.id.k3.familytree.relationship;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for spouse and ex-spouse partnership relationships.
 */
public interface PartnershipRelationshipRepository extends JpaRepository<PartnershipRelationship, Long> {

    boolean existsByPersonAIdAndPersonBId(Long personAId, Long personBId);

    @Query("""
            select p from PartnershipRelationship p
            join fetch p.personA
            join fetch p.personB
            where p.personA.id = :personId or p.personB.id = :personId
            order by p.id
            """)
    List<PartnershipRelationship> findAllByPersonIdWithPersons(@Param("personId") Long personId);

    @Query("""
            select p from PartnershipRelationship p
            join fetch p.personA
            join fetch p.personB
            where p.personA.id in :personIds or p.personB.id in :personIds
            order by p.id
            """)
    List<PartnershipRelationship> findAllInvolvingAnyPersonId(@Param("personIds") Collection<Long> personIds);

    @Query("""
            select p from PartnershipRelationship p
            join fetch p.personA
            join fetch p.personB
            where p.personA.id in :personIds and p.personB.id in :personIds
            order by p.id
            """)
    List<PartnershipRelationship> findEdgesWithinPersonIds(@Param("personIds") Collection<Long> personIds);
}
