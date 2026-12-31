# Family Tree — Admin Approval Workflow

Covers the change-request approval workflow for non-admin mutations affecting existing persons, relationships, and photos outside a user's direct-descendant lineage.

> **Related Docs:** [Users, Memberships & Roles](USERS_AND_ROLES.md) · [PII Privacy & Masking](PII_PRIVACY.md) · [ERD](../architecture/ERD.md)

---

## 1. Approval Policy (`ApprovalPolicyService`)

- **Admins Bypass Approval:** Global `ADMIN` (`ROLE_ADMIN`) and `FAMILY_ADMIN` (`ROLE_FAMILY_ADMIN`) apply all changes immediately.
- **Direct-Lineage Boundary for Regular `USER`s:**
  - Allowed set = `{caller's linked personId} ∪ {all direct descendants}` (downward traversal via `parent_child_relationship`). If a user has no linked `personId`, the allowed set is empty.
  - **Newly created unlinked persons:** `POST /persons` applies immediately (`201 Created`) and records `person.created_by_user_id`. A newly created person owned by the caller with no existing relationships yet can be edited, deleted, or linked as a child/partner to `self` or a direct descendant immediately.
  - **Approval Required (`202 Accepted`):** Any regular `USER` mutation targeting an existing person outside `{self ∪ direct descendants}` (or linking to an existing person outside that boundary, including adding a parent above yourself) is queued as a `PENDING` `ChangeRequest` instead of mutating live data immediately.

---

## 2. Intercepted Endpoints & Request Types

When approval is required, existing write endpoints validate the request (including `ACCESS_PERSON_PII_WRITE`, graph cycle/conflict checks, and photo magic-byte/EXIF validation), persist a `ChangeRequest`, and return **`202 Accepted`** with `Location: /change-requests/{id}` and a `ChangeRequestResponse` body.

| Endpoint | `ChangeRequestType` | Immediate When (Regular `USER`) |
| --- | --- | --- |
| `PUT /persons/{id}` | `PERSON_UPDATE` | Target is self, direct descendant, or own unlinked new person. |
| `DELETE /persons/{id}` | `PERSON_DELETE` | Target is self, direct descendant, or own unlinked new person. |
| `POST /relationships/parent-child` | `PARENT_CHILD_CREATE` | `parentId` ∈ self/descendants AND (`childId` ∈ self/descendants OR own unlinked new person). |
| `DELETE /relationships/parent-child/{id}` | `PARENT_CHILD_DELETE` | Both `parent` and `child` ∈ self/descendants. |
| `POST /relationships/partnerships` | `PARTNERSHIP_CREATE` | Both ∈ self/descendants, OR one ∈ self/descendants and the other is own unlinked new person. |
| `PUT`/`PATCH /relationships/partnerships/{id}` | `PARTNERSHIP_UPDATE` | Both `personA` and `personB` ∈ self/descendants. |
| `DELETE /relationships/partnerships/{id}` | `PARTNERSHIP_DELETE` | Both `personA` and `personB` ∈ self/descendants. |
| `POST /persons/{personId}/photos` | `PHOTO_UPLOAD` | Target person is self, direct descendant, or own unlinked new person. |
| `PATCH /persons/{personId}/photos/{photoId}/primary` | `PHOTO_SET_PRIMARY` | Target person is self, direct descendant, or own unlinked new person. |
| `DELETE /persons/{personId}/photos/{photoId}` | `PHOTO_DELETE` | Target person is self, direct descendant, or own unlinked new person. |

---

## 3. Staged Photo Storage Lifecycle

- Binaries are never stored in the database.
- Staged `PHOTO_UPLOAD` files are validated (magic bytes, size, dimensions), EXIF-stripped, and saved via `PhotoStorage` under `families/{familyId}/change-requests/{uuid}.{ext}` with `AFTER_ROLLBACK` cleanup.
- **Approve:** Promotes the staged key directly into `person_photo` (replacing any prior photo and scheduling `AFTER_COMMIT` cleanup of the replaced file).
- **Reject / Cancel:** Schedules `AFTER_COMMIT` deletion of the staged file.

---

## 4. Review & Management Endpoints (`/change-requests`)

All endpoints are strictly scoped to `activeFamilyId` (`404 Not Found` on cross-family or inaccessible IDs).

| Endpoint | Authorization | Notes |
| --- | --- | --- |
| `GET /change-requests?status=&type=` | Authenticated | `ADMIN`/`FAMILY_ADMIN` see all family requests; `USER` sees own submissions only. |
| `GET /change-requests/{id}` | Authenticated | Admin or original submitter only (`404` otherwise). |
| `GET /change-requests/{id}/staged-photo` | Authenticated | Streams pending `PHOTO_UPLOAD` preview (`Cache-Control: no-store, private`). |
| `POST /change-requests/{id}/approve` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | Optional `{ "comment": "..." }`; re-validates invariants and applies atomically. |
| `POST /change-requests/{id}/reject` | `ROLE_ADMIN` or `ROLE_FAMILY_ADMIN` | Optional `{ "comment": "..." }`; cleans up staged photo after commit. |
| `POST /change-requests/{id}/cancel` | Authenticated | Original submitter or admin; cancels a `PENDING` request and cleans up staged photo. |

---

## 5. Audit & Concurrency Safeguards

- `ChangeRequest` uses JPA optimistic locking (`@Version`) and rejects transitions from non-`PENDING` states with `409 Conflict`.
- `PiiAuditLogger` emits `AUDIT.PII` entries (`CHANGE_REQUEST_SUBMIT`, `CHANGE_REQUEST_APPROVE`, `CHANGE_REQUEST_REJECT`, `CHANGE_REQUEST_CANCEL`) logging only actor, `familyId`, `changeRequestId`, `requestType`, and target person IDs—never raw PII payloads.
