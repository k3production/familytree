package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.person.PiiVisibility;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import java.util.List;

/**
 * Response payload representing a person, their typed additional information, and optional photos.
 * For living persons ({@code dateOfDeath == null}), {@code dateOfBirth} is ISO-8601 ({@code yyyy-MM-dd}),
 * year-only ({@code yyyy}), or approximate year ({@code yyyy~}) for privileged callers, or masked to
 * year-only ({@code yyyy} / {@code yyyy~}).
 */
public record PersonResponse(
        Long id,
        String fullName,
        String dateOfBirth,
        String dateOfDeath,
        String placeOfBirth,
        PersonSex sex,
        String alias,
        String address,
        PiiVisibility piiVisibility,
        List<PersonAdditionalFieldDto> additionalFields,
        List<PersonPhotoResponse> photos) {

    public PersonResponse {
        piiVisibility = piiVisibility == null ? PiiVisibility.MASKED : piiVisibility;
        additionalFields = additionalFields == null ? List.of() : List.copyOf(additionalFields);
        photos = photos == null ? List.of() : List.copyOf(photos);
    }
}
