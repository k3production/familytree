package com.id.k3.familytree.security.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Self-service request payload for changing the authenticated user's own password.
 */
public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required") String currentPassword,
        @NotBlank(message = "New password is required")
                @Size(min = 8, max = 128, message = "New password must be between 8 and 128 characters")
                String newPassword) {}
