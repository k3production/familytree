package com.id.k3.familytree.approval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.id.k3.familytree.approval.dto.ChangeRequestResponse;
import com.id.k3.familytree.approval.dto.ReviewChangeRequestRequest;
import com.id.k3.familytree.approval.dto.StagedPhotoPayload;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.PersonService;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.photo.PersonPhotoService;
import com.id.k3.familytree.photo.PhotoFilesDeletedEvent;
import com.id.k3.familytree.photo.PhotoStorage;
import com.id.k3.familytree.photo.dto.PhotoContent;
import com.id.k3.familytree.relationship.RelationshipService;
import com.id.k3.familytree.relationship.dto.CreateParentChildRequest;
import com.id.k3.familytree.relationship.dto.CreatePartnershipRequest;
import com.id.k3.familytree.relationship.dto.UpdatePartnershipRequest;
import com.id.k3.familytree.security.AppUserDetails;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for listing, reviewing, approving, rejecting, and cancelling {@link ChangeRequest}s.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class ChangeRequestService {

    private final ChangeRequestRepository changeRequestRepository;
    private final ApprovalPolicyService approvalPolicyService;
    private final ChangeRequestSubmissionService submissionService;
    private final FamilyContextService familyContextService;
    private final PersonService personService;
    private final RelationshipService relationshipService;
    private final PersonPhotoService personPhotoService;
    private final PhotoStorage photoStorage;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final PiiAuditLogger piiAuditLogger;

    @Transactional(readOnly = true)
    public Page<ChangeRequestResponse> list(
            ChangeRequestStatus status, ChangeRequestType type, Pageable pageable) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        Long requestedByFilter = approvalPolicyService.isAdmin() ? null : requireCurrentActor().getId();
        return changeRequestRepository
                .findFiltered(familyId, status, type, requestedByFilter, pageable)
                .map(submissionService::toResponse);
    }

    @Transactional(readOnly = true)
    public ChangeRequestResponse getById(Long id) {
        ChangeRequest cr = findAccessibleOrThrow(id);
        return submissionService.toResponse(cr);
    }

    @Transactional(readOnly = true)
    public PhotoContent loadStagedPhoto(Long id) {
        ChangeRequest cr = findAccessibleOrThrow(id);
        if (cr.getStatus() != ChangeRequestStatus.PENDING || cr.getStagedPhotoStorageKey() == null) {
            throw new ResourceNotFoundException("Staged photo not found for change request id: " + id);
        }
        StagedPhotoPayload payload = readPayload(cr, StagedPhotoPayload.class);
        Resource resource = photoStorage.load(cr.getStagedPhotoStorageKey());
        String eTag = "\"cr-" + cr.getId() + "-" + cr.getCreatedAt().toEpochMilli() + "\"";
        return new PhotoContent(resource, payload.contentType(), payload.fileSize(), eTag);
    }

    @Transactional
    public ChangeRequestResponse approve(Long id, ReviewChangeRequestRequest review) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        AppUserDetails reviewer = requireCurrentActor();
        ChangeRequest cr = changeRequestRepository
                .findByIdAndFamilyId(id, familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Change request not found with id: " + id));
        ensurePending(cr);

        executeApprovedChange(cr);

        cr.setStatus(ChangeRequestStatus.APPROVED);
        cr.setReviewedByUserId(reviewer.getId());
        cr.setReviewedByUsername(reviewer.getUsername());
        cr.setReviewComment(normalizeComment(review));
        cr.setReviewedAt(Instant.now());
        if (cr.getRequestType() == ChangeRequestType.PHOTO_UPLOAD) {
            cr.setStagedPhotoStorageKey(null);
        }

        ChangeRequest saved = changeRequestRepository.save(cr);
        piiAuditLogger.logChangeRequest(
                "CHANGE_REQUEST_APPROVE",
                saved.getId(),
                saved.getRequestType().name(),
                saved.getTargetPersonId(),
                saved.getSecondaryPersonId());
        log.info(
                "Approved change request changeRequestId={} type={} familyId={}",
                saved.getId(),
                saved.getRequestType(),
                familyId);
        return submissionService.toResponse(saved);
    }

    @Transactional
    public ChangeRequestResponse reject(Long id, ReviewChangeRequestRequest review) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        AppUserDetails reviewer = requireCurrentActor();
        ChangeRequest cr = changeRequestRepository
                .findByIdAndFamilyId(id, familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Change request not found with id: " + id));
        ensurePending(cr);

        scheduleStagedPhotoCleanup(cr);

        cr.setStatus(ChangeRequestStatus.REJECTED);
        cr.setReviewedByUserId(reviewer.getId());
        cr.setReviewedByUsername(reviewer.getUsername());
        cr.setReviewComment(normalizeComment(review));
        cr.setReviewedAt(Instant.now());

        ChangeRequest saved = changeRequestRepository.save(cr);
        piiAuditLogger.logChangeRequest(
                "CHANGE_REQUEST_REJECT",
                saved.getId(),
                saved.getRequestType().name(),
                saved.getTargetPersonId(),
                saved.getSecondaryPersonId());
        log.info(
                "Rejected change request changeRequestId={} type={} familyId={}",
                saved.getId(),
                saved.getRequestType(),
                familyId);
        return submissionService.toResponse(saved);
    }

    @Transactional
    public ChangeRequestResponse cancel(Long id) {
        AppUserDetails actor = requireCurrentActor();
        ChangeRequest cr = findAccessibleOrThrow(id);
        ensurePending(cr);

        scheduleStagedPhotoCleanup(cr);

        cr.setStatus(ChangeRequestStatus.CANCELLED);
        cr.setReviewedByUserId(actor.getId());
        cr.setReviewedByUsername(actor.getUsername());
        cr.setReviewedAt(Instant.now());

        ChangeRequest saved = changeRequestRepository.save(cr);
        piiAuditLogger.logChangeRequest(
                "CHANGE_REQUEST_CANCEL",
                saved.getId(),
                saved.getRequestType().name(),
                saved.getTargetPersonId(),
                saved.getSecondaryPersonId());
        log.info(
                "Cancelled change request changeRequestId={} type={} familyId={}",
                saved.getId(),
                saved.getRequestType(),
                saved.getFamilyId());
        return submissionService.toResponse(saved);
    }

    private void executeApprovedChange(ChangeRequest cr) {
        switch (cr.getRequestType()) {
            case PERSON_UPDATE ->
                personService.applyUpdate(cr.getTargetPersonId(), readPayload(cr, UpdatePersonRequest.class));
            case PERSON_DELETE -> personService.applyDelete(cr.getTargetPersonId());
            case PARENT_CHILD_CREATE ->
                relationshipService.applyCreateParentChild(readPayload(cr, CreateParentChildRequest.class));
            case PARENT_CHILD_DELETE -> relationshipService.applyDeleteParentChild(cr.getTargetEntityId());
            case PARTNERSHIP_CREATE ->
                relationshipService.applyCreatePartnership(readPayload(cr, CreatePartnershipRequest.class));
            case PARTNERSHIP_UPDATE ->
                relationshipService.applyUpdatePartnership(
                        cr.getTargetEntityId(), readPayload(cr, UpdatePartnershipRequest.class));
            case PARTNERSHIP_DELETE -> relationshipService.applyDeletePartnership(cr.getTargetEntityId());
            case PHOTO_UPLOAD ->
                personPhotoService.applyStagedPhotoUpload(
                        cr.getTargetPersonId(),
                        cr.getStagedPhotoStorageKey(),
                        readPayload(cr, StagedPhotoPayload.class));
            case PHOTO_SET_PRIMARY ->
                personPhotoService.applySetPrimary(cr.getTargetPersonId(), cr.getTargetEntityId());
            case PHOTO_DELETE -> personPhotoService.applyDelete(cr.getTargetPersonId(), cr.getTargetEntityId());
        }
    }

    private ChangeRequest findAccessibleOrThrow(Long id) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        if (approvalPolicyService.isAdmin()) {
            return changeRequestRepository
                    .findByIdAndFamilyId(id, familyId)
                    .orElseThrow(() -> new ResourceNotFoundException("Change request not found with id: " + id));
        }
        Long currentUserId = requireCurrentActor().getId();
        return changeRequestRepository
                .findByIdAndFamilyIdAndRequestedByUserId(id, familyId, currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Change request not found with id: " + id));
    }

    private void ensurePending(ChangeRequest cr) {
        if (cr.getStatus() != ChangeRequestStatus.PENDING) {
            throw new ResourceConflictException(
                    "Change request " + cr.getId() + " is already " + cr.getStatus());
        }
    }

    private void scheduleStagedPhotoCleanup(ChangeRequest cr) {
        if (cr.getStagedPhotoStorageKey() != null) {
            eventPublisher.publishEvent(new PhotoFilesDeletedEvent(List.of(cr.getStagedPhotoStorageKey())));
            cr.setStagedPhotoStorageKey(null);
        }
    }

    private AppUserDetails requireCurrentActor() {
        return familyContextService
                .getCurrentUserDetails()
                .orElseThrow(() -> new AccessDeniedException("Authentication is required"));
    }

    private String normalizeComment(ReviewChangeRequestRequest review) {
        if (review == null || review.comment() == null) {
            return null;
        }
        String trimmed = review.comment().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private <T> T readPayload(ChangeRequest cr, Class<T> targetClass) {
        try {
            return objectMapper.readValue(cr.getPayloadJson(), targetClass);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "Failed to deserialize payload for change request id=" + cr.getId(), ex);
        }
    }
}
