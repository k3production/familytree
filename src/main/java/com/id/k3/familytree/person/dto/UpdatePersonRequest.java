package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.person.PersonSex;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Map;

/**
 * Request payload for updating an existing person.
 */
public record UpdatePersonRequest(
        @NotBlank(message = "Full name is required") @Size(max = 255) String fullName,
        @NotNull(message = "Date of birth is required") @PastOrPresent(message = "Date of birth cannot be in the future")
                LocalDate dateOfBirth,
        @PastOrPresent(message = "Date of death cannot be in the future") LocalDate dateOfDeath,
        @NotBlank(message = "Place of birth is required") @Size(max = 255) String placeOfBirth,
        PersonSex sex,
        @Size(max = 255) String alias,
        @Size(max = 500) String address,
        Map<String, String> additionalFields) {}
