package com.id.k3.familytree.photo;

import org.springframework.core.io.Resource;

/**
 * Storage abstraction for person photo binaries (local filesystem, S3, MinIO, etc.).
 */
public interface PhotoStorage {

    void store(String storageKey, byte[] content);

    Resource load(String storageKey);

    void deleteIfExists(String storageKey);
}
