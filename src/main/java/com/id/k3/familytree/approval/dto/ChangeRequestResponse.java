package com.id.k3.familytree.approval.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.id.k3.familytree.approval.ChangeRequestStatus;
import com.id.k3.familytree.approval.ChangeRequestType;
import java.time.Instant;

/**
 * API representation of a change request.
 */
public record ChangeRequestResponse(
        Long id,
        Long familyId,
        ChangeRequestType requestType,
        ChangeRequestStatus status,
        Long targetPersonId,
        Long secondaryPersonId,
        Long targetEntityId,
        JsonNode payload,
        String stagedPhotoUrl,
        Long requestedByUserId,
        String requestedByUsername,
        Long reviewedByUserId,
        String reviewedByUsername,
        String reviewComment,
        Instant createdAt,
        Instant reviewedAt) {}
