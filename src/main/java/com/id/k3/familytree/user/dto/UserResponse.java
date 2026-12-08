package com.id.k3.familytree.user.dto;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import java.time.Instant;
import java.util.Map;

public record UserResponse(
        Long id,
        String username,
        String fullName,
        String email,
        UserRole role,
        boolean enabled,
        Map<ControllerModule, AccessLevel> controllerAccess,
        Instant createdAt,
        Instant updatedAt) {}
