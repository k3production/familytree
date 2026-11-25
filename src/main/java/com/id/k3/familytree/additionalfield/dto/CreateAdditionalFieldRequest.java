package com.id.k3.familytree.additionalfield.dto;

import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload to define a new additional person field.
 */
public record CreateAdditionalFieldRequest(
        @NotBlank
        @Size(max = 100)
        @Pattern(
                regexp = "^[a-z][a-z0-9_]*$",
                message = "Field name must start with a lowercase letter and contain only lowercase letters, digits, or underscores")
        String name,
        @NotBlank @Size(max = 255) String displayName,
        @NotNull AdditionalFieldType fieldType) {}
