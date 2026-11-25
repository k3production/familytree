package com.id.k3.familytree.relationship.dto;

/**
 * Response payload representing a parent-child link.
 */
public record ParentChildResponse(Long id, Long parentId, Long childId) {}
