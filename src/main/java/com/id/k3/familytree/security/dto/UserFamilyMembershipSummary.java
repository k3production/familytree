package com.id.k3.familytree.security.dto;

import com.id.k3.familytree.user.FamilyRole;

public record UserFamilyMembershipSummary(
        Long membershipId, Long familyId, String familyName, FamilyRole role, Long personId) {}
