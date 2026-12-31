package com.id.k3.familytree.user.dto;

import com.id.k3.familytree.security.dto.UserFamilyMembershipSummary;
import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record UserResponse(
        Long id,
        String username,
        String fullName,
        String email,
        boolean globalAdmin,
        UserRole role,
        boolean enabled,
        int failedLoginAttempts,
        boolean locked,
        Instant lockedAt,
        boolean mustChangePassword,
        Long familyId,
        Long personId,
        Map<ControllerModule, AccessLevel> controllerAccess,
        List<UserFamilyMembershipSummary> memberships,
        Instant createdAt,
        Instant updatedAt) {}
