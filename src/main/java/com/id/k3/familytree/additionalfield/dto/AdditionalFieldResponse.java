package com.id.k3.familytree.additionalfield.dto;

import com.id.k3.familytree.additionalfield.AdditionalFieldScope;
import com.id.k3.familytree.additionalfield.AdditionalFieldType;

/**
 * Response representation of an additional field definition.
 */
public record AdditionalFieldResponse(
        Long id,
        String name,
        String displayName,
        AdditionalFieldType fieldType,
        boolean sensitive,
        AdditionalFieldScope scope,
        Long familyId) {}
