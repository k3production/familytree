package com.id.k3.familytree.photo;

/**
 * Domain event published when a new photo file is written so it can be cleaned up if the transaction rolls back.
 */
public record PhotoFileStoredEvent(String storageKey) {}
