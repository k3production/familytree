package com.id.k3.familytree.additionalfield.dto;

import com.id.k3.familytree.additionalfield.AdditionalFieldScope;
import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import io.swagger.v3.oas.annotations.media.Schema;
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
        @NotNull AdditionalFieldType fieldType,
        @Schema(
                        description = "Whether this field contains sensitive PII and should be masked (defaults to true)",
                        example = "true")
                Boolean sensitive,
        @Schema(
                        description = "Definition scope: GLOBAL (global ADMIN only) or FAMILY (defaults to FAMILY when in a family context)",
                        example = "FAMILY")
                AdditionalFieldScope scope) {

    public CreateAdditionalFieldRequest(String name, String displayName, AdditionalFieldType fieldType) {
        this(name, displayName, fieldType, true, null);
    }

    public CreateAdditionalFieldRequest(
            String name, String displayName, AdditionalFieldType fieldType, Boolean sensitive) {
        this(name, displayName, fieldType, sensitive, null);
    }

    public boolean sensitiveOrDefault() {
        return sensitive == null || sensitive;
    }
}
