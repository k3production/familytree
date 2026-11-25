package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.person.PersonSex;
import java.time.LocalDate;

/**
 * Query parameters for searching persons.
 */
public record PersonSearchCriteria(
        String fullName,
        String alias,
        String placeOfBirth,
        String address,
        PersonSex sex,
        LocalDate dateOfBirth,
        LocalDate bornFrom,
        LocalDate bornTo,
        String fieldName,
        String fieldValue) {}
