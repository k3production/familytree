package com.id.k3.familytree.user.dto;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.FamilyRole;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record CreateFamilyMembershipRequest(
        Long userId,
        String username,
        @NotNull(message = "Family role is required") FamilyRole role,
        Long personId,
        Map<@NotNull ControllerModule, @NotNull AccessLevel> controllerAccess) {}
