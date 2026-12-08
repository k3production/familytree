package com.id.k3.familytree.relationship.dto;

import com.id.k3.familytree.person.PersonSex;
import java.time.LocalDate;

/**
 * Person node inside a multi-generation flat family graph response.
 * For living persons ({@code dateOfDeath == null}), {@code dateOfBirth} is ISO-8601 ({@code yyyy-MM-dd})
 * for privileged callers or year-only ({@code yyyy}) when masked.
 */
public record PersonTreeNodeDto(
        Long id,
        String fullName,
        String dateOfBirth,
        LocalDate dateOfDeath,
        String placeOfBirth,
        PersonSex sex,
        String alias,
        int generationOffset) {}
