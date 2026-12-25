package com.id.k3.familytree.user.dto;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.FamilyRole;
import java.time.Instant;
import java.util.Map;

public record FamilyMembershipResponse(
        Long id,
        Long userId,
        String username,
        String userFullName,
        Long familyId,
        String familyName,
        FamilyRole role,
        Long personId,
        Map<ControllerModule, AccessLevel> controllerAccess,
        Instant createdAt,
        Instant updatedAt) {}
