package com.id.k3.familytree.relationship.dto;

/**
 * Directed parent-to-child edge in a flat family graph response.
 */
public record ParentChildEdgeDto(Long relationshipId, Long parentId, Long childId) {}
