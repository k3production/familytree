package com.id.k3.familytree.user.dto;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.ControllerModule;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record UpdateControllerAccessRequest(
        @NotNull(message = "Controller access map is required")
                Map<@NotNull ControllerModule, @NotNull AccessLevel> controllerAccess) {}
