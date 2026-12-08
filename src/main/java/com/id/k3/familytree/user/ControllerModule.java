package com.id.k3.familytree.user;

/**
 * Controllable application modules assignable to non-admin users.
 */
public enum ControllerModule {
    PERSON,
    PERSON_PII,
    PHOTO,
    RELATIONSHIP,
    TREE,
    ADDITIONAL_FIELD;

    public String readAuthority() {
        return "ACCESS_" + name() + "_READ";
    }

    public String writeAuthority() {
        return "ACCESS_" + name() + "_WRITE";
    }
}
