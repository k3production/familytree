package com.id.k3.familytree.additionalfield.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to update an existing additional field definition's display label and sensitivity.
 */
public record UpdateAdditionalFieldRequest(
        @NotBlank @Size(max = 255) String displayName,
        @Schema(
                        description = "Optional sensitivity flag (omitting preserves existing value)",
                        example = "true")
                Boolean sensitive) {

    public UpdateAdditionalFieldRequest(String displayName) {
        this(displayName, null);
    }
}
