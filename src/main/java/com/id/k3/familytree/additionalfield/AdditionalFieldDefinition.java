package com.id.k3.familytree.additionalfield;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Definition of a user-defined additional field for person records, scoped either globally or to a single family.
 */
@Entity
@Table(
        name = "additional_field_definition",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_afd_family_name",
                        columnNames = {"family_id", "name"}))
public class AdditionalFieldDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "field_type", nullable = false, length = 20)
    private AdditionalFieldType fieldType;

    @Column(name = "sensitive", nullable = false)
    private boolean sensitive = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 20)
    private AdditionalFieldScope scope = AdditionalFieldScope.GLOBAL;

    @Column(name = "family_id", updatable = false)
    private Long familyId;

    protected AdditionalFieldDefinition() {}

    public AdditionalFieldDefinition(String name, String displayName, AdditionalFieldType fieldType) {
        this(name, displayName, fieldType, true, AdditionalFieldScope.GLOBAL, null);
    }

    public AdditionalFieldDefinition(
            String name, String displayName, AdditionalFieldType fieldType, boolean sensitive) {
        this(name, displayName, fieldType, sensitive, AdditionalFieldScope.GLOBAL, null);
    }

    public AdditionalFieldDefinition(
            String name,
            String displayName,
            AdditionalFieldType fieldType,
            boolean sensitive,
            AdditionalFieldScope scope,
            Long familyId) {
        this.name = name;
        this.displayName = displayName;
        this.fieldType = fieldType;
        this.sensitive = sensitive;
        this.scope = scope == null ? AdditionalFieldScope.GLOBAL : scope;
        this.familyId = familyId;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public AdditionalFieldType getFieldType() {
        return fieldType;
    }

    public void setFieldType(AdditionalFieldType fieldType) {
        this.fieldType = fieldType;
    }

    public boolean isSensitive() {
        return sensitive;
    }

    public void setSensitive(boolean sensitive) {
        this.sensitive = sensitive;
    }

    public AdditionalFieldScope getScope() {
        return scope;
    }

    public Long getFamilyId() {
        return familyId;
    }
}
