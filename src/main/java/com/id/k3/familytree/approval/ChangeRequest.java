package com.id.k3.familytree.approval;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * Represents a user-submitted family tree mutation awaiting or having undergone admin approval.
 */
@Entity
@Table(name = "change_request")
public class ChangeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "family_id", nullable = false, updatable = false)
    private Long familyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, updatable = false, length = 40)
    private ChangeRequestType requestType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ChangeRequestStatus status = ChangeRequestStatus.PENDING;

    @Column(name = "target_person_id")
    private Long targetPersonId;

    @Column(name = "secondary_person_id")
    private Long secondaryPersonId;

    @Column(name = "target_entity_id")
    private Long targetEntityId;

    @Column(name = "payload_json", length = 16000)
    private String payloadJson;

    @Column(name = "staged_photo_storage_key", length = 512)
    private String stagedPhotoStorageKey;

    @Column(name = "requested_by_user_id")
    private Long requestedByUserId;

    @Column(name = "requested_by_username", nullable = false, updatable = false, length = 100)
    private String requestedByUsername;

    @Column(name = "reviewed_by_user_id")
    private Long reviewedByUserId;

    @Column(name = "reviewed_by_username", length = 100)
    private String reviewedByUsername;

    @Column(name = "review_comment", length = 1000)
    private String reviewComment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    protected ChangeRequest() {}

    public ChangeRequest(
            Long familyId,
            ChangeRequestType requestType,
            Long targetPersonId,
            Long secondaryPersonId,
            Long targetEntityId,
            String payloadJson,
            String stagedPhotoStorageKey,
            Long requestedByUserId,
            String requestedByUsername,
            Instant createdAt) {
        this.familyId = familyId;
        this.requestType = requestType;
        this.status = ChangeRequestStatus.PENDING;
        this.targetPersonId = targetPersonId;
        this.secondaryPersonId = secondaryPersonId;
        this.targetEntityId = targetEntityId;
        this.payloadJson = payloadJson;
        this.stagedPhotoStorageKey = stagedPhotoStorageKey;
        this.requestedByUserId = requestedByUserId;
        this.requestedByUsername = requestedByUsername;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getFamilyId() {
        return familyId;
    }

    public ChangeRequestType getRequestType() {
        return requestType;
    }

    public ChangeRequestStatus getStatus() {
        return status;
    }

    public void setStatus(ChangeRequestStatus status) {
        this.status = status;
    }

    public Long getTargetPersonId() {
        return targetPersonId;
    }

    public Long getSecondaryPersonId() {
        return secondaryPersonId;
    }

    public Long getTargetEntityId() {
        return targetEntityId;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public String getStagedPhotoStorageKey() {
        return stagedPhotoStorageKey;
    }

    public void setStagedPhotoStorageKey(String stagedPhotoStorageKey) {
        this.stagedPhotoStorageKey = stagedPhotoStorageKey;
    }

    public Long getRequestedByUserId() {
        return requestedByUserId;
    }

    public String getRequestedByUsername() {
        return requestedByUsername;
    }

    public Long getReviewedByUserId() {
        return reviewedByUserId;
    }

    public void setReviewedByUserId(Long reviewedByUserId) {
        this.reviewedByUserId = reviewedByUserId;
    }

    public String getReviewedByUsername() {
        return reviewedByUsername;
    }

    public void setReviewedByUsername(String reviewedByUsername) {
        this.reviewedByUsername = reviewedByUsername;
    }

    public String getReviewComment() {
        return reviewComment;
    }

    public void setReviewComment(String reviewComment) {
        this.reviewComment = reviewComment;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public Long getVersion() {
        return version;
    }
}
