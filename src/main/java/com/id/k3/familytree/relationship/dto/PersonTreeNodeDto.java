package com.id.k3.familytree.relationship.dto;

import com.id.k3.familytree.person.PersonSex;

/**
 * Person node inside a multi-generation flat family graph response.
 * For living persons ({@code dateOfDeath == null}), {@code dateOfBirth} is ISO-8601 ({@code yyyy-MM-dd}),
 * year-only ({@code yyyy}), or approximate year ({@code yyyy~}) for privileged callers, or masked to
 * year-only ({@code yyyy} / {@code yyyy~}).
 */
public record PersonTreeNodeDto(
        Long id,
        String fullName,
        String dateOfBirth,
        String dateOfDeath,
        String placeOfBirth,
        PersonSex sex,
        String alias,
        int generationOffset) {}
