# Family Tree — Users, Memberships & Roles

Covers the `AppUser` / `FamilyMembership` identity model, role hierarchy, per-module authorities, tenant isolation, endpoint permission matrix, and management safeguards.

> **Related Docs:** [Authentication & Login Lockout](AUTH.md) · [PII Privacy & Masking](PII_PRIVACY.md) · [ERD](../architecture/ERD.md)

---

## 1. Identity Model

- **`AppUser` (`app_user`):** Global login identity (`username` lowercase 3–100 chars `[A-Za-z0-9._-]+`, BCrypt `passwordHash` input 8–128 chars, `fullName`, optional unique `email`, `globalAdmin`, `enabled`, `failedLoginAttempts`, `locked`, `lockedAt`, `mustChangePassword`).
- **`FamilyMembership` (`family_membership`):** Links a non-admin `AppUser` to one or more families (`uk_fm_user_family`). Each membership has its own `FamilyRole` (`FAMILY_ADMIN` or `USER`), optional 1:1 `personId` link in the same family (`uk_fm_person_id`), and `controllerAccess` map. Deleting the linked `Person` sets `person_id = NULL`.
- **Bootstrap Admin (`AdminBootstrapRunner`):** On startup, seeds an initial global `ADMIN` when `BOOTSTRAP_ADMIN_ENABLED=true` and no `global_admin = true` user exists yet.

---

## 2. Roles & Module Permissions

### Role Hierarchy
| Role | Scope | Granted Authorities | Summary |
| --- | --- | --- | --- |
| `ADMIN` (`globalAdmin=true`) | Platform-wide | `ROLE_ADMIN` + all 6 modules `READ`/`WRITE` | Manages all families, users, cross-family memberships, and `GLOBAL` fields. Switches into a family to access family data. |
| `FAMILY_ADMIN` | Active family | `ROLE_FAMILY_ADMIN` + all 6 modules `READ`/`WRITE` | Full read/write within active family (profile, memberships, single-family users, persons, photos, relationships, tree, imports, `FAMILY` fields). |
| `USER` | Active family | `ROLE_USER` + configured `ACCESS_<MODULE>_*` | Restricted to explicitly granted module access levels. |
| *Unselected Family* | None (`activeFamilyId=null`) | `ROLE_USER` only | Can only call `GET /auth/me` and `POST /auth/switch-family`. |

### Controllable Modules (`ControllerModule` × `AccessLevel`)
For `USER` memberships, `READ` grants `ACCESS_<MODULE>_READ`; `READ_WRITE` grants both `_READ` and `_WRITE`; omitting a module grants no access. Attempting to restrict `controllerAccess` on `ADMIN` or `FAMILY_ADMIN` returns `400`.

| Module | Authorities | Controls |
| --- | --- | --- |
| `PERSON` | `ACCESS_PERSON_READ` / `_WRITE` | Person CRUD & search (also required with `RELATIONSHIP` for `/siblings`). |
| `PERSON_PII` | `ACCESS_PERSON_PII_READ` / `_WRITE` | Unmasked living PII + PII search sorting (`READ`); editing DOB/DOD/address/`piiVisibility`/sensitive fields (`WRITE`). |
| `PHOTO` | `ACCESS_PHOTO_READ` / `_WRITE` | Photo listing/download & embedded photos in `PersonResponse` (`READ`); upload/primary/delete (`WRITE`). |
| `RELATIONSHIP` | `ACCESS_RELATIONSHIP_READ` / `_WRITE` | Parents, children, siblings, partnerships (`READ`/`WRITE`). |
| `TREE` | `ACCESS_TREE_READ` / `_WRITE` | Multi-generation tree graph (`GET /persons/{personId}/tree`). |
| `ADDITIONAL_FIELD` | `ACCESS_ADDITIONAL_FIELD_READ` / `_WRITE` | Field definition listing (`READ`); `FAMILY`-scoped CRUD (`WRITE`). |

---

## 3. Tenant Isolation & Endpoint Permission Matrix

- Every family-scoped operation enforces `FamilyContextService.requireCurrentFamilyId()` (`400` if `activeFamilyId == null`; **`404 Not Found`** on cross-family IDs to prevent enumeration).
- `FAMILY_ADMIN` holds all `ACCESS_*` authorities in their active family and satisfies every `hasAuthority('ACCESS_*')` check there.

| Domain & Endpoint | Required Role / Authority | Scoping & Notes |
| --- | --- | --- |
| `POST /families`, `DELETE /families/{id}` | `ROLE_ADMIN` | Delete blocked (`400`) if family is non-empty. |
| `GET`/`PUT /families`, `GET /families/{id}`, `POST /families/{id}/reset` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | `FAMILY_ADMIN` scoped to active family only (`404` otherwise); reset clears tree data and unlinks `personId` while keeping memberships. |
| `POST /families/{familyId}/memberships` | `ROLE_ADMIN` | Links existing non-admin user (`userId` or `username`). |
| `GET`/`PUT`/`PATCH`/`DELETE /families/{familyId}/memberships/**` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | `FAMILY_ADMIN` restricted to active family; `DELETE` removes membership without deleting `AppUser`. |
| `POST`/`GET` `/users`, `GET /users/{id}` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | `FAMILY_ADMIN` scoped to active family only. |
| `PUT`/`DELETE /users/{id}`, `PATCH /users/{id}/password`, `POST /users/{id}/unlock` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | `FAMILY_ADMIN` blocked (`403`) on global `ADMIN` or multi-family accounts; password reset clears lockout and sets `mustChangePassword = true`. |
| `PATCH /users/{id}/controller-access` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | Targets active/only family (`400` if ambiguous multi-family user). |
| `POST`/`PUT`/`DELETE /persons/**` | `ROLE_ADMIN` or `ACCESS_PERSON_WRITE` | `PUT` PII/sensitive edits also require `ACCESS_PERSON_PII_WRITE`. |
| `GET /persons/{id}`, `POST /persons/search` | `ROLE_ADMIN` or `ACCESS_PERSON_READ` | PII masked; PII sort requires `ACCESS_PERSON_PII_READ`. |
| `PATCH /persons/me/privacy` | Authenticated (with linked `personId`) | Self-service `piiVisibility` update without write authorities. |
| `GET` `/persons/{id}/photos/**` | `ROLE_ADMIN` or `ACCESS_PHOTO_READ` | Streams binary with `Cache-Control: no-store, private`. |
| `POST`/`PATCH`/`DELETE` `/persons/{id}/photos/**` | `ROLE_ADMIN` or `ACCESS_PHOTO_WRITE` | Single photo per person (upload replaces previous). |
| `GET /persons/{id}/parents\|children\|partnerships` | `ROLE_ADMIN` or `ACCESS_RELATIONSHIP_READ` | Scoped to `activeFamilyId`. |
| `GET /persons/{id}/siblings` | `ROLE_ADMIN` or (`ACCESS_RELATIONSHIP_READ` & `ACCESS_PERSON_READ`) | Returns masked `PersonResponse` list. |
| `POST`/`PUT`/`PATCH`/`DELETE /relationships/**` | `ROLE_ADMIN` or `ACCESS_RELATIONSHIP_WRITE` | Both persons must belong to `activeFamilyId`. |
| `GET /persons/{id}/tree` | `ROLE_ADMIN` or `ACCESS_TREE_READ` | Bounded flat graph with PII masking on living nodes. |
| `GET /additional-fields/**` | `ROLE_ADMIN` or `ACCESS_ADDITIONAL_FIELD_READ` | `GLOBAL` + active family's `FAMILY` fields. |
| `POST`/`PUT`/`DELETE /additional-fields/**` | `ROLE_ADMIN` or `ACCESS_ADDITIONAL_FIELD_WRITE` | Only global `ADMIN` can mutate `GLOBAL` definitions. |
| `GET /change-requests/**`, `POST /change-requests/{id}/cancel` | Authenticated (active family) | `ADMIN`/`FAMILY_ADMIN` see all family requests; `USER` sees/cancels own only (`404` otherwise). |
| `POST /change-requests/{id}/approve\|reject` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | Applies or rejects `PENDING` requests in `activeFamilyId` (`409` if already resolved). |
| `POST /imports/famtree` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | Imports into `activeFamilyId` (optional `resetBeforeImport=true`); custom fields created as `FAMILY`. |

---

## 4. Management Safeguards

1. **Last Active Admin Guard:** The last enabled global `ADMIN` cannot be demoted, disabled, or deleted (`400`).
2. **Global Admin Separation:** Global `ADMIN` cannot hold a `familyId`, `personId`, or `FamilyMembership` (`400`). Promoting a user to `ADMIN` deletes their existing memberships.
3. **Multi-Family Account Protection:** `FAMILY_ADMIN` cannot update, reset password, unlock, or delete a user belonging to >1 family (`403`) — remove them via `DELETE /families/{familyId}/memberships/{membershipId}` instead.
4. **No Cross-Family Linking by `FAMILY_ADMIN`:** Only global `ADMIN` can link existing users into another family.
5. **1:1 Person Link Validation:** Linked `personId` must exist in the target family (`404`) and not be linked to another membership (`409`).
