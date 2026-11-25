package com.id.k3.familytree.relationship.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload to link a parent and a child.
 */
public record CreateParentChildRequest(
        @NotNull(message = "Parent ID is required") Long parentId,
        @NotNull(message = "Child ID is required") Long childId) {}
