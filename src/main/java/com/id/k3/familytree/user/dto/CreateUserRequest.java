package com.id.k3.familytree.user.dto;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record CreateUserRequest(
        @NotBlank(message = "Username is required")
                @Size(min = 3, max = 100, message = "Username must be between 3 and 100 characters")
                @Pattern(
                        regexp = "^[A-Za-z0-9._-]+$",
                        message = "Username may only contain letters, digits, dots, underscores, and hyphens")
                String username,
        @NotBlank(message = "Password is required")
                @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
                String password,
        @NotBlank(message = "Full name is required")
                @Size(max = 255, message = "Full name must not exceed 255 characters")
                String fullName,
        @Email(message = "Email must be valid")
                @Size(max = 255, message = "Email must not exceed 255 characters")
                String email,
        @NotNull(message = "Role is required") UserRole role,
        Boolean enabled,
        Long familyId,
        Long personId,
        Map<@NotNull ControllerModule, @NotNull AccessLevel> controllerAccess) {}
