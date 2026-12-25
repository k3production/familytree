package com.id.k3.familytree.user.dto;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record UpdateUserRequest(
        @NotBlank(message = "Full name is required")
                @Size(max = 255, message = "Full name must not exceed 255 characters")
                String fullName,
        @Email(message = "Email must be valid")
                @Size(max = 255, message = "Email must not exceed 255 characters")
                String email,
        @NotNull(message = "Role is required") UserRole role,
        @NotNull(message = "Enabled status is required") Boolean enabled,
        Long familyId,
        Long personId,
        Map<@NotNull ControllerModule, @NotNull AccessLevel> controllerAccess) {}
