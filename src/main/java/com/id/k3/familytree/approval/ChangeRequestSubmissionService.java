package com.id.k3.familytree.approval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.id.k3.familytree.approval.dto.ChangeRequestResponse;
import com.id.k3.familytree.approval.dto.StagedPhotoPayload;
import com.id.k3.familytree.security.AppUserDetails;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists pending {@link ChangeRequest} entries and converts them to API DTOs.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class ChangeRequestSubmissionService {

    private final ChangeRequestRepository changeRequestRepository;
    private final FamilyContextService familyContextService;
    private final ObjectMapper objectMapper;
    private final PiiAuditLogger piiAuditLogger;

    @Transactional
    public ChangeRequestResponse submit(
            ChangeRequestType requestType,
            Long targetPersonId,
            Long secondaryPersonId,
            Long targetEntityId,
            Object payload) {
        return createAndSave(requestType, targetPersonId, secondaryPersonId, targetEntityId, payload, null);
    }

    @Transactional
    public ChangeRequestResponse submitStagedPhotoUpload(
            Long targetPersonId, String stagedStorageKey, StagedPhotoPayload payload) {
        return createAndSave(
                ChangeRequestType.PHOTO_UPLOAD, targetPersonId, null, null, payload, stagedStorageKey);
    }

    public ChangeRequestResponse toResponse(ChangeRequest cr) {
        JsonNode payloadNode = parsePayload(cr.getPayloadJson());
        String stagedPhotoUrl = (cr.getStatus() == ChangeRequestStatus.PENDING
                        && cr.getStagedPhotoStorageKey() != null)
                ? "/change-requests/" + cr.getId() + "/staged-photo"
                : null;
        return new ChangeRequestResponse(
                cr.getId(),
                cr.getFamilyId(),
                cr.getRequestType(),
                cr.getStatus(),
                cr.getTargetPersonId(),
                cr.getSecondaryPersonId(),
                cr.getTargetEntityId(),
                payloadNode,
                stagedPhotoUrl,
                cr.getRequestedByUserId(),
                cr.getRequestedByUsername(),
                cr.getReviewedByUserId(),
                cr.getReviewedByUsername(),
                cr.getReviewComment(),
                cr.getCreatedAt(),
                cr.getReviewedAt());
    }

    private ChangeRequestResponse createAndSave(
            ChangeRequestType requestType,
            Long targetPersonId,
            Long secondaryPersonId,
            Long targetEntityId,
            Object payload,
            String stagedPhotoStorageKey) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        AppUserDetails actor = familyContextService
                .getCurrentUserDetails()
                .orElseThrow(() -> new AccessDeniedException("Authentication is required"));

        String payloadJson = serializePayload(payload);
        ChangeRequest request = new ChangeRequest(
                familyId,
                requestType,
                targetPersonId,
                secondaryPersonId,
                targetEntityId,
                payloadJson,
                stagedPhotoStorageKey,
                actor.getId(),
                actor.getUsername(),
                Instant.now());
        ChangeRequest saved = changeRequestRepository.save(request);

        piiAuditLogger.logChangeRequest(
                "CHANGE_REQUEST_SUBMIT", saved.getId(), requestType.name(), targetPersonId, secondaryPersonId);
        log.info(
                "Submitted change request changeRequestId={} type={} familyId={} targetPersonId={}",
                saved.getId(),
                requestType,
                familyId,
                targetPersonId);
        return toResponse(saved);
    }

    private String serializePayload(Object payload) {
        if (payload == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize change request payload", ex);
        }
    }

    private JsonNode parsePayload(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(payloadJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to parse stored change request payload", ex);
        }
    }
}
