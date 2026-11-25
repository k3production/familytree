package com.id.k3.familytree.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties controlling family tree traversal bounds.
 */
@Validated
@ConfigurationProperties(prefix = "familytree.tree")
public record TreeProperties(
        @Min(0) @Max(20) int defaultUpDepth,
        @Min(0) @Max(20) int defaultDownDepth,
        @Min(1) @Max(50) int maxDepth) {}
