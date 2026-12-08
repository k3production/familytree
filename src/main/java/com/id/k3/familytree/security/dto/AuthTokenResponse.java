package com.id.k3.familytree.security.dto;

import com.id.k3.familytree.user.UserRole;
import java.util.List;

public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String username,
        UserRole role,
        List<String> authorities) {}
