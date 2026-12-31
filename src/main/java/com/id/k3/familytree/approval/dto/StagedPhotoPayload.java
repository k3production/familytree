package com.id.k3.familytree.approval.dto;

/**
 * Metadata stored in {@code payload_json} for a staged {@code PHOTO_UPLOAD} change request.
 */
public record StagedPhotoPayload(
        String contentType,
        long fileSize,
        String originalFilename,
        String caption,
        Boolean primary) {}
