package com.id.k3.familytree.user;

/**
 * Application-level roles governing coarse access control.
 */
public enum UserRole {
    ADMIN,
    USER;

    public String authority() {
        return "ROLE_" + name();
    }
}
