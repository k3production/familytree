package com.id.k3.familytree.family.dto;

import java.time.Instant;

public record FamilyResponse(
        Long id, String name, String description, Instant createdAt, Instant updatedAt) {}
