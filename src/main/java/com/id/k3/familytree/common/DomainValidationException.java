package com.id.k3.familytree.common;

/**
 * Thrown when domain-level business validation fails (e.g., relationship cycles or invalid field value).
 */
public class DomainValidationException extends RuntimeException {

    public DomainValidationException(String message) {
        super(message);
    }
}
