package com.id.k3.familytree.relationship.dto;

import com.id.k3.familytree.relationship.PartnershipStatus;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Request payload to update the status or dates of an existing partnership.
 */
public record UpdatePartnershipRequest(
        @NotNull(message = "Partnership status is required") PartnershipStatus status,
        LocalDate startDate,
        LocalDate endDate) {}
