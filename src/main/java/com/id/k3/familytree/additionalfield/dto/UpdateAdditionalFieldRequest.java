package com.id.k3.familytree.additionalfield.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to update an existing additional field definition's display label.
 */
public record UpdateAdditionalFieldRequest(@NotBlank @Size(max = 255) String displayName) {}
