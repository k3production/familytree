package com.id.k3.familytree.security.dto;

import com.id.k3.familytree.user.UserRole;
import java.util.List;

public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String username,
        boolean globalAdmin,
        UserRole role,
        Long activeFamilyId,
        Long personId,
        List<String> authorities,
        List<UserFamilyMembershipSummary> memberships) {}
