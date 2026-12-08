package com.id.k3.familytree.photo.dto;

import org.springframework.core.io.Resource;

/**
 * Streamable photo binary payload with HTTP response metadata.
 */
public record PhotoContent(Resource resource, String contentType, long fileSize, String eTag) {}
