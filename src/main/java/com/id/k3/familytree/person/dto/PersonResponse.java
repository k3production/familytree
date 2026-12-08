package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import java.time.LocalDate;
import java.util.List;

/**
 * Response payload representing a person, their typed additional information, and optional photos.
 * For living persons ({@code dateOfDeath == null}), {@code dateOfBirth} is ISO-8601 ({@code yyyy-MM-dd})
 * for privileged callers or year-only ({@code yyyy}) when masked.
 */
public record PersonResponse(
        Long id,
        String fullName,
        String dateOfBirth,
        LocalDate dateOfDeath,
        String placeOfBirth,
        PersonSex sex,
        String alias,
        String address,
        List<PersonAdditionalFieldDto> additionalFields,
        List<PersonPhotoResponse> photos) {

    public PersonResponse {
        additionalFields = additionalFields == null ? List.of() : List.copyOf(additionalFields);
        photos = photos == null ? List.of() : List.copyOf(photos);
    }
}
