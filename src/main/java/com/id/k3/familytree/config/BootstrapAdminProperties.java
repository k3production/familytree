package com.id.k3.familytree.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for optional initial admin seeding on an empty database.
 */
@ConfigurationProperties(prefix = "familytree.security.bootstrap-admin")
public record BootstrapAdminProperties(
        boolean enabled, String username, String password, String fullName, String email) {}
