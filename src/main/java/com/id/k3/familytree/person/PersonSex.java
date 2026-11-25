package com.id.k3.familytree.person;

/**
 * Biological or recorded sex of a person.
 */
public enum PersonSex {
    M("Male"),
    F("Female");

    private final String label;

    PersonSex(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
