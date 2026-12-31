package com.id.k3.familytree.person;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Core person entity storing basic biographical details.
 */
@Entity
@Table(name = "person")
public class Person {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "family_id", nullable = false, updatable = false)
    private Long familyId;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    @Column(name = "date_of_birth", length = 10)
    private String dateOfBirth;

    @Column(name = "date_of_death", length = 10)
    private String dateOfDeath;

    @Column(name = "place_of_birth", length = 255)
    private String placeOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "sex", length = 16)
    private PersonSex sex;

    @Column(name = "alias", length = 255)
    private String alias;

    @Column(name = "address", length = 500)
    private String address;

    @Enumerated(EnumType.STRING)
    @Column(name = "pii_visibility", nullable = false, length = 30)
    private PiiVisibility piiVisibility = PiiVisibility.MASKED;

    @Column(name = "created_by_user_id")
    private Long createdByUserId;

    protected Person() {}

    public Person(
            String fullName,
            String dateOfBirth,
            String placeOfBirth,
            PersonSex sex,
            String alias,
            String address) {
        this(fullName, dateOfBirth, null, placeOfBirth, sex, alias, address);
    }

    public Person(
            String fullName,
            String dateOfBirth,
            String dateOfDeath,
            String placeOfBirth,
            PersonSex sex,
            String alias,
            String address) {
        this(fullName, dateOfBirth, dateOfDeath, placeOfBirth, sex, alias, address, PiiVisibility.MASKED);
    }

    public Person(
            String fullName,
            String dateOfBirth,
            String dateOfDeath,
            String placeOfBirth,
            PersonSex sex,
            String alias,
            String address,
            PiiVisibility piiVisibility) {
        this(null, fullName, dateOfBirth, dateOfDeath, placeOfBirth, sex, alias, address, piiVisibility);
    }

    public Person(
            Long familyId,
            String fullName,
            String dateOfBirth,
            String dateOfDeath,
            String placeOfBirth,
            PersonSex sex,
            String alias,
            String address,
            PiiVisibility piiVisibility) {
        this.familyId = familyId;
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.dateOfDeath = dateOfDeath;
        this.placeOfBirth = placeOfBirth;
        this.sex = sex;
        this.alias = alias;
        this.address = address;
        this.piiVisibility = piiVisibility == null ? PiiVisibility.MASKED : piiVisibility;
    }

    public Long getId() {
        return id;
    }

    public Long getFamilyId() {
        return familyId;
    }

    public void setFamilyId(Long familyId) {
        this.familyId = familyId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(String dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getDateOfDeath() {
        return dateOfDeath;
    }

    public void setDateOfDeath(String dateOfDeath) {
        this.dateOfDeath = dateOfDeath;
    }

    public String getPlaceOfBirth() {
        return placeOfBirth;
    }

    public void setPlaceOfBirth(String placeOfBirth) {
        this.placeOfBirth = placeOfBirth;
    }

    public PersonSex getSex() {
        return sex;
    }

    public void setSex(PersonSex sex) {
        this.sex = sex;
    }

    public String getAlias() {
        return alias;
    }

    public void setAlias(String alias) {
        this.alias = alias;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public PiiVisibility getPiiVisibility() {
        return piiVisibility;
    }

    public void setPiiVisibility(PiiVisibility piiVisibility) {
        this.piiVisibility = piiVisibility == null ? PiiVisibility.MASKED : piiVisibility;
    }

    public Long getCreatedByUserId() {
        return createdByUserId;
    }

    public void setCreatedByUserId(Long createdByUserId) {
        this.createdByUserId = createdByUserId;
    }
}
