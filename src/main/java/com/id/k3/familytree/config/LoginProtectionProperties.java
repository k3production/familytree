package com.id.k3.familytree.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for failed-login account lockout protection.
 */
@Validated
@ConfigurationProperties(prefix = "familytree.security.login-protection")
public record LoginProtectionProperties(
        @Min(value = 1, message = "maxFailedAttempts must be at least 1") int maxFailedAttempts) {}
