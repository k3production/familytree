# Family Tree — Entity-Relationship Diagram (ERD) & Database Schema

This document describes the relational database schema for the **Family Tree** backend application (`PostgreSQL 16` / `H2` in PostgreSQL compatibility mode), as defined by Liquibase changelogs `001-init.yaml` through `015-add-change-requests.yaml` (`src/main/resources/db/changelog/db.changelog-master.yaml`) and validated by Hibernate (`spring.jpa.hibernate.ddl-auto=validate`).

---

## 1. Entity-Relationship Diagram

```mermaid
erDiagram
    family {
        BIGINT id PK "Auto-increment"
        VARCHAR name UK "NOT NULL, max 255"
        VARCHAR description "NULL, max 1000"
        TIMESTAMPTZ created_at "NOT NULL"
        TIMESTAMPTZ updated_at "NOT NULL"
    }

    app_user {
        BIGINT id PK "Auto-increment"
        VARCHAR username UK "NOT NULL, max 100"
        VARCHAR password_hash "NOT NULL, max 255 (BCrypt)"
        VARCHAR full_name "NOT NULL, max 255"
        VARCHAR email UK "NULL, max 255"
        BOOLEAN global_admin "NOT NULL, default false"
        BOOLEAN enabled "NOT NULL, default true"
        INT failed_login_attempts "NOT NULL, default 0"
        BOOLEAN locked "NOT NULL, default false"
        TIMESTAMPTZ locked_at "NULL"
        BOOLEAN must_change_password "NOT NULL, default false"
        TIMESTAMPTZ created_at "NOT NULL"
        TIMESTAMPTZ updated_at "NOT NULL"
    }

    family_membership {
        BIGINT id PK "Auto-increment"
        BIGINT user_id FK,UK "NOT NULL, UK(user_id, family_id)"
        BIGINT family_id FK,UK "NOT NULL, UK(user_id, family_id)"
        VARCHAR role "NOT NULL (FAMILY_ADMIN | USER)"
        BIGINT person_id FK,UK "NULL, 1:1 optional link to person"
        TIMESTAMPTZ created_at "NOT NULL"
        TIMESTAMPTZ updated_at "NOT NULL"
    }

    family_membership_controller_access {
        BIGINT membership_id PK,FK "NOT NULL"
        VARCHAR controller_name PK "NOT NULL, max 50"
        VARCHAR access_level "NOT NULL (READ | READ_WRITE)"
    }

    person {
        BIGINT id PK "Auto-increment"
        BIGINT family_id FK "NOT NULL"
        VARCHAR full_name "NOT NULL, max 255"
        VARCHAR date_of_birth "NULL, max 10 (yyyy, yyyy~, or yyyy-MM-dd)"
        VARCHAR date_of_death "NULL, max 10 (yyyy, yyyy~, or yyyy-MM-dd)"
        VARCHAR place_of_birth "NULL, max 255"
        VARCHAR sex "NULL (M | F)"
        VARCHAR alias "NULL, max 255"
        VARCHAR address "NULL, max 500"
        VARCHAR pii_visibility "NOT NULL, default MASKED"
    }

    person_photo {
        BIGINT id PK "Auto-increment"
        BIGINT person_id FK,UK "NOT NULL, 1:1 unique per person"
        VARCHAR storage_key UK "NOT NULL, max 512"
        VARCHAR content_type "NOT NULL, max 100"
        BIGINT file_size "NOT NULL"
        VARCHAR original_filename "NULL, max 255"
        VARCHAR caption "NULL, max 500"
        BOOLEAN is_primary "NOT NULL, default false"
        TIMESTAMPTZ created_at "NOT NULL"
    }

    additional_field_definition {
        BIGINT id PK "Auto-increment"
        VARCHAR name UK "NOT NULL, UK(family_id, name)"
        VARCHAR display_name "NOT NULL, max 255"
        VARCHAR field_type "NOT NULL (NUMBER | STRING | DATE)"
        BOOLEAN sensitive "NOT NULL, default true"
        VARCHAR scope "NOT NULL, default GLOBAL (GLOBAL | FAMILY)"
        BIGINT family_id FK,UK "NULL when GLOBAL, UK(family_id, name)"
    }

    person_additional_field_value {
        BIGINT id PK "Auto-increment"
        BIGINT person_id FK,UK "NOT NULL, UK(person_id, field_definition_id)"
        BIGINT field_definition_id FK,UK "NOT NULL, UK(person_id, field_definition_id)"
        VARCHAR string_value "NOT NULL, max 1000"
    }

    parent_child_relationship {
        BIGINT id PK "Auto-increment"
        BIGINT parent_id FK,UK "NOT NULL, UK(parent_id, child_id)"
        BIGINT child_id FK,UK "NOT NULL, UK(parent_id, child_id)"
    }

    partnership_relationship {
        BIGINT id PK "Auto-increment"
        BIGINT person_a_id FK,UK "NOT NULL, person_a_id < person_b_id"
        BIGINT person_b_id FK,UK "NOT NULL, UK(person_a_id, person_b_id)"
        VARCHAR status "NOT NULL (SPOUSE | EX_SPOUSE)"
        DATE start_date "NULL"
        DATE end_date "NULL"
    }

    family ||--o{ person : "owns"
    family ||--o{ family_membership : "has members"
    family |o--o{ additional_field_definition : "defines family-scoped fields"

    app_user ||--o{ family_membership : "belongs to families"
    family_membership ||--o{ family_membership_controller_access : "grants module access"
    person |o--o| family_membership : "linked account (SET NULL)"

    person |o--o| person_photo : "has photo (at most 1)"
    person ||--o{ person_additional_field_value : "has custom values"
    additional_field_definition ||--o{ person_additional_field_value : "defines"

    person ||--o{ parent_child_relationship : "is parent in"
    person ||--o{ parent_child_relationship : "is child in"
    person ||--o{ partnership_relationship : "is person_a in"
    person ||--o{ partnership_relationship : "is person_b in"
```

---

## 2. Schema Domains & Table Reference

The database consists of **10 tables** organized into four logical domains:

1. **Multi-Tenancy & Identity:** `family`, `app_user`, `family_membership`, `family_membership_controller_access`
2. **Core Person & Media:** `person`, `person_photo`
3. **Dynamic Additional Fields:** `additional_field_definition`, `person_additional_field_value`
4. **Familial Relationships:** `parent_child_relationship`, `partnership_relationship`

---

### 2.1 Multi-Tenancy & Identity

#### `family`
Top-level tenant representing an isolated family tree. Mapped by `com.id.k3.familytree.family.Family`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `name` | `VARCHAR(255)` | No | — | `UK` (`uk_family_name`) | Unique family name. |
| `description` | `VARCHAR(1000)` | Yes | — | — | Optional family description. |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | No | — | — | Creation timestamp (`Instant`). |
| `updated_at` | `TIMESTAMP WITH TIME ZONE` | No | — | — | Last update timestamp (`Instant`). |

---

#### `app_user`
Application user account storing identity, credentials, and global administrator flag. Mapped by `com.id.k3.familytree.user.AppUser`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `username` | `VARCHAR(100)` | No | — | `UK` (`uk_app_user_username`) | Unique login username. |
| `password_hash` | `VARCHAR(255)` | No | — | — | BCrypt-encoded password hash. |
| `full_name` | `VARCHAR(255)` | No | — | — | User's display name. |
| `email` | `VARCHAR(255)` | Yes | — | `UK` (`uk_app_user_email`) | Optional unique email address. |
| `global_admin` | `BOOLEAN` | No | `false` | — | Grants platform-wide `ROLE_ADMIN` across all families. |
| `enabled` | `BOOLEAN` | No | `true` | — | Account active flag. |
| `failed_login_attempts` | `INT` | No | `0` | — | Consecutive failed login attempt counter (reset on successful login or admin unlock/password reset). |
| `locked` | `BOOLEAN` | No | `false` | — | Permanent account lockout flag set once `failed_login_attempts` reaches the threshold; cleared only by an admin unlock or password reset. |
| `locked_at` | `TIMESTAMP WITH TIME ZONE` | Yes | — | — | Timestamp (`Instant`) when the account was locked. `NULL` when not locked. |
| `must_change_password` | `BOOLEAN` | No | `false` | — | When `true`, user must call `POST /auth/change-password` before accessing other endpoints (set on admin create/reset). |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | No | — | — | Creation timestamp (`Instant`). |
| `updated_at` | `TIMESTAMP WITH TIME ZONE` | No | — | — | Last update timestamp (`Instant`). |

---

#### `family_membership`
Associates an `app_user` with a `family`, defining their family-level role and optional 1-to-1 link to a `person` within that family. Mapped by `com.id.k3.familytree.user.FamilyMembership`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `user_id` | `BIGINT` | No | — | `FK` (`fk_fm_user` → `app_user.id`, `ON DELETE CASCADE`), `UK` (`uk_fm_user_family`) | Owning user account. |
| `family_id` | `BIGINT` | No | — | `FK` (`fk_fm_family` → `family.id`), `UK` (`uk_fm_user_family`) | Target family tenant. |
| `role` | `VARCHAR(20)` | No | — | — | `FamilyRole`: `FAMILY_ADMIN` or `USER`. |
| `person_id` | `BIGINT` | Yes | — | `FK` (`fk_fm_person` → `person.id`, `ON DELETE SET NULL`), `UK` (`uk_fm_person_id`) | Optional 1:1 link to a `person` in the same family (used for lineage-based PII unmasking and self-service privacy). |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | No | — | — | Creation timestamp (`Instant`). |
| `updated_at` | `TIMESTAMP WITH TIME ZONE` | No | — | — | Last update timestamp (`Instant`). |

**Indexes:**
- `idx_fm_user_id` on `(user_id)`
- `idx_fm_family_id` on `(family_id)`

**Unique Constraints:**
- `uk_fm_user_family` on `(user_id, family_id)` — a user can hold at most one membership per family.
- `uk_fm_person_id` on `(person_id)` — a person can be linked to at most one membership.

---

#### `family_membership_controller_access`
Fine-grained per-module permissions for a `family_membership` (primarily used when `role = 'USER'`). Mapped as an `@ElementCollection` on `FamilyMembership`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `membership_id` | `BIGINT` | No | — | `PK` (`pk_family_membership_controller_access`), `FK` (`fk_fm_access_membership` → `family_membership.id`, `ON DELETE CASCADE`) | Owning family membership. |
| `controller_name` | `VARCHAR(50)` | No | — | `PK` (`pk_family_membership_controller_access`) | `ControllerModule`: `PERSON`, `PERSON_PII`, `PHOTO`, `RELATIONSHIP`, `TREE`, `ADDITIONAL_FIELD`. |
| `access_level` | `VARCHAR(20)` | No | — | — | `AccessLevel`: `READ` or `READ_WRITE`. |

---

### 2.2 Core Person & Media

#### `person`
Core biographical record scoped to a single `family`. Mapped by `com.id.k3.familytree.person.Person`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `family_id` | `BIGINT` | No | — | `FK` (`fk_person_family` → `family.id`) | Owning family tenant. |
| `full_name` | `VARCHAR(255)` | No | — | — | Person's full name. |
| `date_of_birth` | `VARCHAR(10)` | Yes | — | — | Partial, approximate, or full ISO-8601 date (`yyyy`, `yyyy~`, or `yyyy-MM-dd`). |
| `date_of_death` | `VARCHAR(10)` | Yes | — | — | Partial, approximate, or full ISO-8601 date (`yyyy`, `yyyy~`, or `yyyy-MM-dd`). `NULL` indicates living. |
| `place_of_birth` | `VARCHAR(255)` | Yes | — | — | Birthplace. |
| `sex` | `VARCHAR(16)` | Yes | — | — | `PersonSex`: `M` or `F`. |
| `alias` | `VARCHAR(255)` | Yes | — | — | Optional nickname or alias. |
| `address` | `VARCHAR(500)` | Yes | — | — | Residential address (masked for living persons unless authorized). |
| `pii_visibility` | `VARCHAR(30)` | No | `'MASKED'` | — | `PiiVisibility`: `MASKED`, `UNMASKED_TO_PARENTS`, `UNMASKED_TO_ALL`. |
| `created_by_user_id` | `BIGINT` | Yes | — | `FK` (`fk_person_created_by_user` → `app_user.id`, `ON DELETE SET NULL`) | Creating user ID (used by approval policy to recognize newly created unlinked persons). |

**Indexes:**
- `idx_person_full_name` on `(full_name)`
- `idx_person_alias` on `(alias)`
- `idx_person_family_id` on `(family_id)`

---

#### `person_photo`
Metadata for the single optional photo attached to a `person` (uploading a new photo replaces any existing one). Binary image files are stored externally via `PhotoStorage` (referenced by `storage_key`). Mapped by `com.id.k3.familytree.photo.PersonPhoto`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `person_id` | `BIGINT` | No | — | `FK` (`fk_person_photo_person` → `person.id`, `ON DELETE CASCADE`), `UK` (`uk_person_photo_person_id`) | Owning person (at most one photo per person). |
| `storage_key` | `VARCHAR(512)` | No | — | `UK` (`uk_person_photo_storage_key`) | Relative external storage key (e.g., `families/{familyId}/persons/{personId}/{uuid}.{ext}`). |
| `content_type` | `VARCHAR(100)` | No | — | — | Validated MIME type (`image/jpeg`, `image/png`, `image/webp`). |
| `file_size` | `BIGINT` | No | — | — | Stored file size in bytes. |
| `original_filename` | `VARCHAR(255)` | Yes | — | — | Original uploaded filename. |
| `caption` | `VARCHAR(500)` | Yes | — | — | Optional photo caption. |
| `is_primary` | `BOOLEAN` | No | `false` | — | Always `true` for newly uploaded photos (single photo per person). |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | No | — | — | Upload timestamp (`Instant`). |

**Unique Constraints:**
- `uk_person_photo_person_id` on `(person_id)` — enforces at most one photo per person.
- `uk_person_photo_storage_key` on `(storage_key)`

---

### 2.3 Dynamic Additional Fields

#### `additional_field_definition`
Defines custom typed attributes attachable to persons, scoped either globally (`GLOBAL`) or to a single family (`FAMILY`). Mapped by `com.id.k3.familytree.additionalfield.AdditionalFieldDefinition`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `name` | `VARCHAR(100)` | No | — | `UK` (`uk_afd_family_name`) | Canonical field key (e.g., `email`, `phone`). |
| `display_name` | `VARCHAR(255)` | No | — | — | Human-readable UI label. |
| `field_type` | `VARCHAR(20)` | No | — | — | `AdditionalFieldType`: `NUMBER`, `STRING`, `DATE`. |
| `sensitive` | `BOOLEAN` | No | `true` | — | When `true`, values are treated as sensitive PII and omitted for unauthorized callers. |
| `scope` | `VARCHAR(20)` | No | `'GLOBAL'` | — | `AdditionalFieldScope`: `GLOBAL` or `FAMILY`. |
| `family_id` | `BIGINT` | Yes | — | `FK` (`fk_afd_family` → `family.id`), `UK` (`uk_afd_family_name`) | `NULL` for `GLOBAL` definitions; owning family ID for `FAMILY` definitions. |

**Indexes:**
- `idx_afd_family_id` on `(family_id)`

**Unique Constraints:**
- `uk_afd_family_name` on `(family_id, name)`

---

#### `person_additional_field_value`
Stores a single dynamic attribute value for a `person`, persisted as a canonical string and typed in memory according to `additional_field_definition.field_type`. Mapped by `com.id.k3.familytree.person.PersonAdditionalFieldValue`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `person_id` | `BIGINT` | No | — | `FK` (`fk_pafv_person` → `person.id`, `ON DELETE CASCADE`), `UK` (`uk_person_additional_field`) | Owning person. |
| `field_definition_id` | `BIGINT` | No | — | `FK` (`fk_pafv_definition` → `additional_field_definition.id`, `ON DELETE CASCADE`), `UK` (`uk_person_additional_field`) | Referenced field definition. |
| `string_value` | `VARCHAR(1000)` | No | — | — | Canonical string representation (`BigDecimal`, `String`, or ISO `LocalDate`). |

**Unique Constraints:**
- `uk_person_additional_field` on `(person_id, field_definition_id)` — at most one value per field per person.

---

### 2.4 Familial Relationships

#### `parent_child_relationship`
Directed edge linking a parent `person` to a child `person`. Supports more than two parents per child (e.g., biological and adoptive). Mapped by `com.id.k3.familytree.relationship.ParentChildRelationship`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `parent_id` | `BIGINT` | No | — | `FK` (`fk_pcr_parent` → `person.id`, `ON DELETE CASCADE`), `UK` (`uk_parent_child`) | Parent person. |
| `child_id` | `BIGINT` | No | — | `FK` (`fk_pcr_child` → `person.id`, `ON DELETE CASCADE`), `UK` (`uk_parent_child`) | Child person. |

**Indexes:**
- `idx_pcr_child_id` on `(child_id)`

**Unique Constraints:**
- `uk_parent_child` on `(parent_id, child_id)`

---

#### `partnership_relationship`
Undirected edge representing a marriage or partnership between two persons, stored in canonical ID order (`person_a_id < person_b_id`). Mapped by `com.id.k3.familytree.relationship.PartnershipRelationship`.

| Column | Type | Nullable | Default | Keys / Constraints | Description |
| --- | --- | --- | --- | --- | --- |
| `id` | `BIGINT` | No | Auto-increment | `PK` | Surrogate primary key. |
| `person_a_id` | `BIGINT` | No | — | `FK` (`fk_partnership_person_a` → `person.id`, `ON DELETE CASCADE`), `UK` (`uk_partnership_pair`) | Lower-ID partner (`person_a_id < person_b_id`). |
| `person_b_id` | `BIGINT` | No | — | `FK` (`fk_partnership_person_b` → `person.id`, `ON DELETE CASCADE`), `UK` (`uk_partnership_pair`) | Higher-ID partner (`person_a_id < person_b_id`). |
| `status` | `VARCHAR(20)` | No | — | — | `PartnershipStatus`: `SPOUSE` or `EX_SPOUSE`. |
| `start_date` | `DATE` | Yes | — | — | Optional partnership start date. |
| `end_date` | `DATE` | Yes | — | — | Optional partnership end date. |

**Indexes:**
- `idx_partnership_person_b` on `(person_b_id)`

**Unique Constraints:**
- `uk_partnership_pair` on `(person_a_id, person_b_id)`

---

## 3. Foreign Keys & Referential Integrity Summary

| Constraint Name | Child Table (Column) | Parent Table (Column) | Cardinality | On Delete |
| --- | --- | --- | --- | --- |
| `fk_person_family` | `person.family_id` | `family.id` | Many-to-One | Restrict (default) |
| `fk_fm_family` | `family_membership.family_id` | `family.id` | Many-to-One | Restrict (default) |
| `fk_fm_user` | `family_membership.user_id` | `app_user.id` | Many-to-One | `CASCADE` |
| `fk_fm_person` | `family_membership.person_id` | `person.id` | Zero/One-to-One | `SET NULL` |
| `fk_fm_access_membership` | `family_membership_controller_access.membership_id` | `family_membership.id` | Many-to-One | `CASCADE` |
| `fk_afd_family` | `additional_field_definition.family_id` | `family.id` | Many-to-One (optional) | Restrict (default) |
| `fk_pafv_person` | `person_additional_field_value.person_id` | `person.id` | Many-to-One | `CASCADE` |
| `fk_pafv_definition` | `person_additional_field_value.field_definition_id` | `additional_field_definition.id` | Many-to-One | `CASCADE` |
| `fk_person_photo_person` | `person_photo.person_id` | `person.id` | Zero/One-to-One | `CASCADE` |
| `fk_pcr_parent` | `parent_child_relationship.parent_id` | `person.id` | Many-to-One | `CASCADE` |
| `fk_pcr_child` | `parent_child_relationship.child_id` | `person.id` | Many-to-One | `CASCADE` |
| `fk_partnership_person_a` | `partnership_relationship.person_a_id` | `person.id` | Many-to-One | `CASCADE` |
| `fk_partnership_person_b` | `partnership_relationship.person_b_id` | `person.id` | Many-to-One | `CASCADE` |

---

## 4. Seeded Data & Application-Level Invariants

### Seeded Data
- **Default Additional Fields (`009-seed-default-additional-fields.yaml`):** Seeds two `GLOBAL`, `sensitive = true`, `STRING` field definitions (`email` / `Email` and `phone` / `Phone`) if not already present.
- **Bootstrap Admin (`AdminBootstrapRunner`):** On application startup, if `BOOTSTRAP_ADMIN_ENABLED=true` and no `global_admin = true` user exists, inserts an initial `app_user` with `global_admin = true`.

### Application-Enforced Invariants
- **Tenant Isolation:** Every `parent_child_relationship`, `partnership_relationship`, and `family_membership.person_id` link must reference `person` rows belonging to the same `family_id`.
- **Family Deletion Guard:** Deleting a `family` is blocked at the service layer if any `person`, `family_membership`, or `FAMILY`-scoped `additional_field_definition` still references it.
- **Additional Field Scope Consistency:** `scope = 'GLOBAL'` requires `family_id IS NULL` (case-insensitive uniqueness enforced by service logic since SQL unique constraints allow multiple `NULL`s in PostgreSQL); `scope = 'FAMILY'` requires `family_id IS NOT NULL`.
- **Relationship Graph Integrity:**
  - `parent_child_relationship` forbids self-parenting (`parent_id = child_id`) and ancestor cycles.
  - `partnership_relationship` enforces canonical ordering (`person_a_id < person_b_id`) and `start_date <= end_date` when both are provided.
- **Single Photo Replacement:** Each `person` can have at most one `person_photo` (`uk_person_photo_person_id`). Uploading a new photo replaces the previous record and schedules post-commit cleanup of the replaced file.

---

## 5. Liquibase Migration History

| Changelog File | Summary of Schema Changes |
| --- | --- |
| `001-init.yaml` | Created `person`, `additional_field_definition`, `person_additional_field_value`, `parent_child_relationship`, and `partnership_relationship`. |
| `002-add-person-photos.yaml` | Created `person_photo` table and `idx_person_photo_person_id`. |
| `003-add-users.yaml` | Created `app_user` and `app_user_controller_access` (later superseded by `011`). |
| `004-add-person-date-of-death.yaml` | Added nullable `person.date_of_death` (`DATE`). |
| `005-make-birth-fields-optional.yaml` | Made `person.place_of_birth` and `person.date_of_birth` nullable; changed `date_of_birth` to `VARCHAR(10)` to support year-only dates. |
| `006-allow-year-only-date-of-death.yaml` | Changed `person.date_of_death` from `DATE` to `VARCHAR(10)` to support year-only dates. |
| `007-link-user-to-person-and-pii-visibility.yaml` | Added `app_user.person_id` (later moved to `family_membership`) and `person.pii_visibility` (default `MASKED`). |
| `008-add-additional-field-sensitive.yaml` | Added `additional_field_definition.sensitive` (`BOOLEAN`, default `true`). |
| `009-seed-default-additional-fields.yaml` | Seeded default `email` and `phone` additional field definitions. |
| `010-add-multi-family.yaml` | Created `family`; added `family_id` to `person`, `app_user`, and `additional_field_definition`; added `scope` and `(family_id, name)` uniqueness on `additional_field_definition`. |
| `011-add-family-memberships.yaml` | Added `app_user.global_admin`; created `family_membership` and `family_membership_controller_access`; migrated data and dropped legacy `app_user_controller_access` and `app_user` (`role`, `family_id`, `person_id`) columns. |
| `012-enforce-single-photo-per-person.yaml` | Deduplicated any existing multi-photo rows per person, replaced `idx_person_photo_person_id` with unique constraint `uk_person_photo_person_id` on `person_photo(person_id)`. |
| `013-add-login-lockout.yaml` | Added `failed_login_attempts` (`INT`, default `0`), `locked` (`BOOLEAN`, default `false`), and `locked_at` (`TIMESTAMP WITH TIME ZONE`, nullable) columns to `app_user` for permanent failed-login lockout. |
| `014-add-must-change-password.yaml` | Added `must_change_password` (`BOOLEAN`, default `false`) column to `app_user` to enforce password rotation on first login after admin creation or password reset. |
| `015-add-change-requests.yaml` | Added nullable `person.created_by_user_id` (`ON DELETE SET NULL`) and created `change_request` table with family/requester/status indexes and optimistic locking (`version`). |
