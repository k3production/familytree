package com.id.k3.familytree.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for JWT signing and validation.
 */
@Validated
@ConfigurationProperties(prefix = "familytree.security.jwt")
public record JwtProperties(
        @NotBlank @Size(min = 32, message = "JWT secret must be at least 32 characters for HS256") String secret,
        @NotBlank String issuer,
        @NotNull Duration expiration) {}
