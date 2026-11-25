package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.person.PersonSex;
import java.time.LocalDate;
import java.util.List;

/**
 * Response payload representing a person and their typed additional information.
 */
public record PersonResponse(
        Long id,
        String fullName,
        LocalDate dateOfBirth,
        String placeOfBirth,
        PersonSex sex,
        String alias,
        String address,
        List<PersonAdditionalFieldDto> additionalFields) {

    public PersonResponse {
        additionalFields = additionalFields == null ? List.of() : List.copyOf(additionalFields);
    }
}
