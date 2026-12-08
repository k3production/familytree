package com.id.k3.familytree.photo.dto;

import java.time.Instant;

/**
 * Lightweight photo metadata and download URL returned in API responses.
 */
public record PersonPhotoResponse(
        Long id,
        String url,
        String contentType,
        long fileSize,
        String caption,
        boolean primary,
        Instant createdAt) {}
