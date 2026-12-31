package com.id.k3.familytree.approval;

/**
 * Type of mutation captured in a {@link ChangeRequest}.
 */
public enum ChangeRequestType {
    PERSON_UPDATE,
    PERSON_DELETE,
    PARENT_CHILD_CREATE,
    PARENT_CHILD_DELETE,
    PARTNERSHIP_CREATE,
    PARTNERSHIP_UPDATE,
    PARTNERSHIP_DELETE,
    PHOTO_UPLOAD,
    PHOTO_SET_PRIMARY,
    PHOTO_DELETE
}
