package com.id.k3.familytree.relationship.dto;

import com.id.k3.familytree.person.PersonSex;
import java.time.LocalDate;

/**
 * Person node inside a multi-generation flat family graph response.
 */
public record PersonTreeNodeDto(
        Long id,
        String fullName,
        LocalDate dateOfBirth,
        String placeOfBirth,
        PersonSex sex,
        String alias,
        int generationOffset) {}
