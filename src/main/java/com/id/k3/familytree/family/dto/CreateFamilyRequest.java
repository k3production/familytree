package com.id.k3.familytree.family.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateFamilyRequest(
        @NotBlank(message = "Family name is required")
                @Size(max = 255, message = "Family name must not exceed 255 characters")
                String name,
        @Size(max = 1000, message = "Description must not exceed 1000 characters")
                String description) {}
