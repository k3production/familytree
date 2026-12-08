package com.id.k3.familytree.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for person photo storage and upload validation.
 */
@Validated
@ConfigurationProperties(prefix = "familytree.photo")
public record PhotoStorageProperties(
        @NotBlank String baseDir,
        @Min(1) long maxFileSizeBytes,
        @NotEmpty Set<String> allowedContentTypes) {

    public PhotoStorageProperties {
        allowedContentTypes = allowedContentTypes == null ? Set.of() : Set.copyOf(allowedContentTypes);
    }
}
