package com.id.k3.familytree.user;

/**
 * Role held by a user within a specific family membership.
 */
public enum FamilyRole {
    FAMILY_ADMIN,
    USER;

    public String authority() {
        return "ROLE_" + name();
    }

    public UserRole toUserRole() {
        return this == FAMILY_ADMIN ? UserRole.FAMILY_ADMIN : UserRole.USER;
    }

    public static FamilyRole fromUserRole(UserRole role) {
        return switch (role) {
            case FAMILY_ADMIN -> FAMILY_ADMIN;
            case USER -> USER;
            case ADMIN -> throw new IllegalArgumentException("ADMIN is a global role, not a family role");
        };
    }
}
