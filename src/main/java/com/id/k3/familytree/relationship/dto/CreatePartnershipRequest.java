package com.id.k3.familytree.relationship.dto;

import com.id.k3.familytree.relationship.PartnershipStatus;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Request payload to create a spouse or ex-spouse partnership between two persons.
 */
public record CreatePartnershipRequest(
        @NotNull(message = "First person ID is required") Long personAId,
        @NotNull(message = "Second person ID is required") Long personBId,
        @NotNull(message = "Partnership status is required") PartnershipStatus status,
        LocalDate startDate,
        LocalDate endDate) {}
