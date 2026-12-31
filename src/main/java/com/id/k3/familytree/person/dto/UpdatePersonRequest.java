package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.person.PiiVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * Request payload for updating an existing person.
 */
public record UpdatePersonRequest(
        @NotBlank(message = "Full name is required") @Size(max = 255) String fullName,
        @ValidPartialDate(fieldName = "Date of birth")
                @Schema(
                        description = "Optional date of birth in yyyy-MM-dd, yyyy, or yyyy~ (approximate year) format",
                        example = "1944-01-16")
                String dateOfBirth,
        @ValidPartialDate(fieldName = "Date of death")
                @Schema(
                        description = "Optional date of death in yyyy-MM-dd, yyyy, or yyyy~ (approximate year) format",
                        example = "1998-09-01")
                String dateOfDeath,
        @Size(max = 255) String placeOfBirth,
        PersonSex sex,
        @Size(max = 255) String alias,
        @Size(max = 500) String address,
        @Schema(
                        description = "Optional PII visibility policy (omitting preserves existing value)",
                        example = "MASKED")
                PiiVisibility piiVisibility,
        Map<String, String> additionalFields) {}
