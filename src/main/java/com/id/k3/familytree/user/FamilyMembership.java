package com.id.k3.familytree.user;

import com.id.k3.familytree.family.Family;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Associates an {@link AppUser} with a {@link Family}, defining their family-level role,
 * optional linked person within that family, and per-module access levels.
 */
@Entity
@Table(
        name = "family_membership",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_fm_user_family",
                        columnNames = {"user_id", "family_id"}))
public class FamilyMembership {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_id", nullable = false, updatable = false)
    private Family family;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private FamilyRole role;

    @Column(name = "person_id", unique = true)
    private Long personId;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "family_membership_controller_access", joinColumns = @JoinColumn(name = "membership_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "controller_name", length = 50, nullable = false)
    @Enumerated(EnumType.STRING)
    @Column(name = "access_level", length = 20, nullable = false)
    private Map<ControllerModule, AccessLevel> controllerAccess = new EnumMap<>(ControllerModule.class);

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FamilyMembership() {}

    public FamilyMembership(
            AppUser user,
            Family family,
            FamilyRole role,
            Long personId,
            Map<ControllerModule, AccessLevel> controllerAccess) {
        this.user = user;
        this.family = family;
        this.role = role;
        this.personId = personId;
        replaceControllerAccess(controllerAccess);
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public AppUser getUser() {
        return user;
    }

    public Family getFamily() {
        return family;
    }

    public FamilyRole getRole() {
        return role;
    }

    public void setRole(FamilyRole role) {
        this.role = role;
    }

    public Long getPersonId() {
        return personId;
    }

    public void setPersonId(Long personId) {
        this.personId = personId;
    }

    public Map<ControllerModule, AccessLevel> getControllerAccess() {
        return Collections.unmodifiableMap(controllerAccess);
    }

    public void replaceControllerAccess(Map<ControllerModule, AccessLevel> newAccess) {
        this.controllerAccess.clear();
        if (newAccess != null) {
            this.controllerAccess.putAll(newAccess);
        }
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
