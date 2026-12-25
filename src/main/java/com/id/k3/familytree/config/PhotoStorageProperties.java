package com.id.k3.familytree.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for person photo storage and upload validation.
 */
@Validated
@ConfigurationProperties(prefix = "familytree.photo")
public record PhotoStorageProperties(
        @NotBlank String baseDir,
        @Min(1) long maxFileSizeBytes,
        @Min(1) int maxWidth,
        @Min(1) int maxHeight,
        @Min(1) long maxPixels,
        @NotEmpty Set<String> allowedContentTypes) {

    public static final int DEFAULT_MAX_WIDTH = 4096;
    public static final int DEFAULT_MAX_HEIGHT = 4096;
    public static final long DEFAULT_MAX_PIXELS = 16_000_000L;

    @ConstructorBinding
    public PhotoStorageProperties {
        allowedContentTypes = allowedContentTypes == null ? Set.of() : Set.copyOf(allowedContentTypes);
    }

    public PhotoStorageProperties(String baseDir, long maxFileSizeBytes, Set<String> allowedContentTypes) {
        this(
                baseDir,
                maxFileSizeBytes,
                DEFAULT_MAX_WIDTH,
                DEFAULT_MAX_HEIGHT,
                DEFAULT_MAX_PIXELS,
                allowedContentTypes);
    }
}
