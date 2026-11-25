package com.id.k3.familytree.relationship.dto;

import com.id.k3.familytree.relationship.PartnershipStatus;
import java.time.LocalDate;

/**
 * Undirected spouse/ex-spouse edge in a flat family graph response.
 */
public record PartnershipEdgeDto(
        Long relationshipId,
        Long personAId,
        Long personBId,
        PartnershipStatus status,
        LocalDate startDate,
        LocalDate endDate) {}
