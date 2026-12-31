package com.id.k3.familytree.user;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for {@link FamilyMembership} associations between users and families.
 */
public interface FamilyMembershipRepository extends JpaRepository<FamilyMembership, Long> {

    @EntityGraph(attributePaths = {"family", "controllerAccess"})
    List<FamilyMembership> findByUserIdOrderByFamilyIdAsc(Long userId);

    @EntityGraph(attributePaths = {"family", "controllerAccess"})
    List<FamilyMembership> findByUserIdInOrderByUserIdAscFamilyIdAsc(Collection<Long> userIds);

    @EntityGraph(attributePaths = {"user", "family", "controllerAccess"})
    Optional<FamilyMembership> findByUserIdAndFamilyId(Long userId, Long familyId);

    @EntityGraph(attributePaths = {"user", "family", "controllerAccess"})
    Optional<FamilyMembership> findByIdAndFamilyId(Long id, Long familyId);

    @EntityGraph(attributePaths = {"user", "family", "controllerAccess"})
    Page<FamilyMembership> findByFamilyId(Long familyId, Pageable pageable);

    boolean existsByFamilyId(Long familyId);

    boolean existsByUserIdAndFamilyId(Long userId, Long familyId);

    boolean existsByPersonId(Long personId);

    boolean existsByPersonIdAndIdNot(Long personId, Long id);

    long countByUserId(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update FamilyMembership m set m.personId = null where m.family.id = :familyId and m.personId is not null")
    int unlinkPersonsByFamilyId(@Param("familyId") Long familyId);
}
