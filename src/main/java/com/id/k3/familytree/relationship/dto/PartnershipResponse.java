package com.id.k3.familytree.relationship.dto;

import com.id.k3.familytree.relationship.PartnershipStatus;
import java.time.LocalDate;

/**
 * Response payload representing a spouse or ex-spouse partnership.
 */
public record PartnershipResponse(
        Long id,
        Long personAId,
        Long personBId,
        PartnershipStatus status,
        LocalDate startDate,
        LocalDate endDate) {}
