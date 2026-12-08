package com.id.k3.familytree.person.dto;

/**
 * Query parameters for searching persons by full name and alias.
 */
public record PersonSearchCriteria(String fullName, String alias) {}
