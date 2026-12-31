package com.id.k3.familytree.family.dto;

/**
 * Summary of records removed and memberships unlinked when resetting a family's tree data.
 */
public record FamilyResetResponse(
        Long familyId,
        int personsDeleted,
        int parentChildRelationshipsDeleted,
        int partnershipsDeleted,
        int additionalFieldDefinitionsDeleted,
        int photosDeleted,
        int changeRequestsDeleted,
        int membershipsUnlinked) {}
