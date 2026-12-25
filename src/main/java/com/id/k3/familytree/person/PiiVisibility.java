package com.id.k3.familytree.person;

/**
 * Controls how a living person's sensitive PII fields (exact date of birth and address)
 * are exposed to other non-privileged users.
 */
public enum PiiVisibility {
    /**
     * Default: masked for other users except self, ancestors, descendants, and current spouse.
     */
    MASKED,

    /**
     * Additionally unmasked for the ancestors (parents, grandparents, etc.) of this person's current spouse.
     */
    UNMASKED_TO_PARENTS,

    /**
     * Unmasked for all authenticated users.
     */
    UNMASKED_TO_ALL
}
