package com.id.k3.familytree.relationship.dto;

import java.util.List;

/**
 * Flat graph DTO representing a multi-generation family tree centered on {@code rootPersonId}.
 */
public record FamilyTreeResponse(
        Long rootPersonId,
        int upDepth,
        int downDepth,
        List<PersonTreeNodeDto> nodes,
        List<ParentChildEdgeDto> parentChildEdges,
        List<PartnershipEdgeDto> partnershipEdges) {

    public FamilyTreeResponse {
        nodes = nodes == null ? List.of() : List.copyOf(nodes);
        parentChildEdges = parentChildEdges == null ? List.of() : List.copyOf(parentChildEdges);
        partnershipEdges = partnershipEdges == null ? List.of() : List.copyOf(partnershipEdges);
    }
}
