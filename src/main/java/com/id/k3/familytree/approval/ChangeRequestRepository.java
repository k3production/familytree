package com.id.k3.familytree.approval;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for family-scoped {@link ChangeRequest} entities.
 */
public interface ChangeRequestRepository extends JpaRepository<ChangeRequest, Long> {

    boolean existsByFamilyId(Long familyId);

    @Query("select cr.stagedPhotoStorageKey from ChangeRequest cr where cr.familyId = :familyId and cr.stagedPhotoStorageKey is not null")
    List<String> findStagedPhotoStorageKeysByFamilyId(@Param("familyId") Long familyId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ChangeRequest cr where cr.familyId = :familyId")
    int deleteByFamilyId(@Param("familyId") Long familyId);

    Optional<ChangeRequest> findByIdAndFamilyId(Long id, Long familyId);

    Optional<ChangeRequest> findByIdAndFamilyIdAndRequestedByUserId(Long id, Long familyId, Long requestedByUserId);

    @Query("""
            select cr from ChangeRequest cr
            where cr.familyId = :familyId
              and (:status is null or cr.status = :status)
              and (:requestType is null or cr.requestType = :requestType)
              and (:requestedByUserId is null or cr.requestedByUserId = :requestedByUserId)
            """)
    Page<ChangeRequest> findFiltered(
            @Param("familyId") Long familyId,
            @Param("status") ChangeRequestStatus status,
            @Param("requestType") ChangeRequestType requestType,
            @Param("requestedByUserId") Long requestedByUserId,
            Pageable pageable);
}
