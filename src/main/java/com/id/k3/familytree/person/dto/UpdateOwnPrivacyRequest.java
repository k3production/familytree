package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.person.PiiVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for an authenticated user to update their own linked person's PII visibility.
 */
public record UpdateOwnPrivacyRequest(
        @NotNull(message = "PII visibility is required")
                @Schema(
                        description = "PII visibility policy: MASKED, UNMASKED_TO_PARENTS, or UNMASKED_TO_ALL",
                        example = "UNMASKED_TO_PARENTS")
                PiiVisibility piiVisibility) {}
