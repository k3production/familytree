package com.id.k3.familytree.relationship;

import com.id.k3.familytree.person.PiiVisibility;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for spouse and ex-spouse partnership relationships.
 */
public interface PartnershipRelationshipRepository extends JpaRepository<PartnershipRelationship, Long> {

    boolean existsByPersonAIdAndPersonBId(Long personAId, Long personBId);

    boolean existsByPersonAIdOrPersonBId(Long personAId, Long personBId);

    Optional<PartnershipRelationship> findByIdAndPersonAFamilyId(Long id, Long familyId);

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

    @Query("""
            select new com.id.k3.familytree.relationship.PartnershipRelationshipRepository$SpouseVisibilityProjection(
                p.personA.id, p.personA.piiVisibility, p.personB.id, p.personB.piiVisibility)
            from PartnershipRelationship p
            where p.status = :status
              and (p.personA.id in :personIds or p.personB.id in :personIds)
            """)
    List<SpouseVisibilityProjection> findSpouseVisibilityByPersonIdsAndStatus(
            @Param("personIds") Collection<Long> personIds, @Param("status") PartnershipStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from PartnershipRelationship r
            where r.personA.id in (select p.id from Person p where p.familyId = :familyId)
               or r.personB.id in (select p.id from Person p where p.familyId = :familyId)
            """)
    int deleteByFamilyId(@Param("familyId") Long familyId);

    record SpouseVisibilityProjection(
            Long personAId,
            PiiVisibility personAPiiVisibility,
            Long personBId,
            PiiVisibility personBPiiVisibility) {}
}
