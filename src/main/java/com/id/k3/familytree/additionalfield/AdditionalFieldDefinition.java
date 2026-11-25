package com.id.k3.familytree.additionalfield;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Definition of a user-defined additional field for person records.
 */
@Entity
@Table(name = "additional_field_definition")
public class AdditionalFieldDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, unique = true, length = 100)
    private String name;

    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "field_type", nullable = false, length = 20)
    private AdditionalFieldType fieldType;

    protected AdditionalFieldDefinition() {}

    public AdditionalFieldDefinition(String name, String displayName, AdditionalFieldType fieldType) {
        this.name = name;
        this.displayName = displayName;
        this.fieldType = fieldType;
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
}
