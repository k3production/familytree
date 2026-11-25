package com.id.k3.familytree.relationship;

import com.id.k3.familytree.person.Person;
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
 * Directed parent-to-child relationship edge allowing more than two parents per child.
 */
@Entity
@Table(
        name = "parent_child_relationship",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_parent_child",
                        columnNames = {"parent_id", "child_id"}))
public class ParentChildRelationship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_id", nullable = false)
    private Person parent;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "child_id", nullable = false)
    private Person child;

    protected ParentChildRelationship() {}

    public ParentChildRelationship(Person parent, Person child) {
        this.parent = parent;
        this.child = child;
    }

    public Long getId() {
        return id;
    }

    public Person getParent() {
        return parent;
    }

    public Person getChild() {
        return child;
    }
}
