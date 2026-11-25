package com.id.k3.familytree.person.dto;

import com.id.k3.familytree.additionalfield.AdditionalFieldType;

/**
 * Typed representation of an additional field value attached to a person.
 */
public record PersonAdditionalFieldDto(
        String name, String displayName, AdditionalFieldType fieldType, Object value) {}
