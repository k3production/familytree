package com.id.k3.familytree.common;

/**
 * Thrown when an operation conflicts with existing domain state (e.g., duplicate key or relationship).
 */
public class ResourceConflictException extends RuntimeException {

    public ResourceConflictException(String message) {
        super(message);
    }
}
