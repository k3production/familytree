package com.id.k3.familytree.person;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Persists a dynamic additional field value for a person as a canonical string.
 */
@Entity
@Table(
        name = "person_additional_field_value",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_person_additional_field",
                        columnNames = {"person_id", "field_definition_id"}))
public class PersonAdditionalFieldValue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "person_id", nullable = false)
    private Person person;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "field_definition_id", nullable = false)
    private AdditionalFieldDefinition fieldDefinition;

    @Column(name = "string_value", nullable = false, length = 1000)
    private String stringValue;

    protected PersonAdditionalFieldValue() {}

    public PersonAdditionalFieldValue(
            Person person, AdditionalFieldDefinition fieldDefinition, String stringValue) {
        this.person = person;
        this.fieldDefinition = fieldDefinition;
        this.stringValue = stringValue;
    }

    public Long getId() {
        return id;
    }

    public Person getPerson() {
        return person;
    }

    public AdditionalFieldDefinition getFieldDefinition() {
        return fieldDefinition;
    }

    public String getStringValue() {
        return stringValue;
    }

    public void setStringValue(String stringValue) {
        this.stringValue = stringValue;
    }
}
