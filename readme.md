# Family Tree Backend API

A Java 25 / Spring Boot 3.5 REST API modular monolith for managing multiple isolated family trees, dynamic person attributes, photos, familial relationships, multi-generation tree graphs, legacy FamTree imports, and multi-family role/module-based access control.

## Tech Stack & Architecture

- **Runtime & Framework:** Java 25 (with Virtual Threads enabled), Spring Boot 3.5.16 (`Web`, `Data JPA`, `Validation`, `Security`, `OAuth2 Resource Server`).
- **Persistence & Migrations:** Dual-mode database support:
  - **PostgreSQL 16** (recommended, via the `postgres` Spring profile and `compose.yaml`).
  - **H2 (in-memory, PostgreSQL compatibility mode)** as the default profile for quick local development (with `/h2-console` enabled).
  - Schema versioning managed by **Liquibase** (`001-init.yaml` through `015-add-change-requests.yaml`) with `hibernate.ddl-auto=validate` and `open-in-view=false`.
- **Mapping & Error Handling:** MapStruct + Lombok for DTO mapping; centralized RFC 9457 `ProblemDetail` error responses (`GlobalExceptionHandler` and `ProblemDetailSecurityHandlers`).
- **Testing:** JUnit 5 unit/slice tests and PostgreSQL Testcontainers integration tests (`FamilytreeIntegrationIT`).

### Package Structure (`com.id.k3.familytree`)

| Package           | Responsibility                                                                                                                            |
| ----------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| `family`          | Multi-family tenant management (`/families`) and tenant lifecycle guards.                                                                 |
| `person`          | Family-scoped person CRUD, JPA Specification-based paginated search, and person additional-field values.                                  |
| `additionalfield` | `GLOBAL` and `FAMILY`-scoped additional field definitions (`NUMBER`, `STRING`, `DATE`, `sensitive`) and typed parsing (`AdditionalFieldValue`). |
| `photo`           | Optional family-scoped person photo uploads, magic-byte validation, metadata stripping, pluggable `PhotoStorage`, and transactional cleanup. |
| `relationship`    | Family-scoped parent-child links, partnerships (`SPOUSE`, `EX_SPOUSE`), sibling queries, cycle prevention, and bounded tree traversal.    |
| `approval`        | Admin approval workflow (`/change-requests`) for non-admin mutations outside self/direct descendants, including staged photo uploads.      |
| `importer`        | Legacy FamTree DOS (`*.nam`, `*.gen`, `*.dat`) importer targeting the active family.                                                      |
| `security`        | Stateless HS256 JWT authentication (`/auth/login`, `/auth/switch-family`, `/auth/me`), `FamilyContextService`, PII masking, and audit logging. |
| `user`            | Global `ADMIN` and `FAMILY_ADMIN` user accounts, multi-family memberships (`/families/{familyId}/memberships`), per-module permissions, and initial admin bootstrap seeding. |
| `config`          | Spring Security, OpenAPI, and typed `@ConfigurationProperties` (`tree`, `photo`, `jwt`, `bootstrap-admin`).                               |
| `common`          | Shared domain exceptions and global RFC 9457 `ProblemDetail` exception handler.                                                           |

---

## Core Functions & API Overview

### 1. Authentication & Authorization

> See [docs/security/AUTH.md](docs/security/AUTH.md) (JWT, family switching, login lockout), [docs/security/USERS_AND_ROLES.md](docs/security/USERS_AND_ROLES.md) (users, memberships, roles, permission matrix), and [docs/security/PII_PRIVACY.md](docs/security/PII_PRIVACY.md) (PII masking, lineage unmasking, audit logging).

All endpoints except `POST /auth/login` (plus Swagger/OpenAPI endpoints `/swagger-ui/**`, `/v3/api-docs/**` when `SWAGGER_ENABLED=true`, and `/h2-console/**` only when running in `default`, `local`, or `dev` profile with `spring.h2.console.enabled=true`) require a valid JWT Bearer token (`Authorization: Bearer <token>`).

- **Token Issuance:** Stateless HS256 JWTs signed with a configurable secret (`JWT_SECRET`, default expiration `PT1H`).
- **Bootstrap Admin:** On startup, `AdminBootstrapRunner` seeds an initial `ADMIN` account if `BOOTSTRAP_ADMIN_ENABLED=true` and no `ADMIN` user exists yet.
- **Roles & Multi-Family Isolation:**
  - Every family's persons, photos, relationships, tree graphs, and `FAMILY`-scoped additional fields are isolated by `familyId`. Cross-family lookups return `404 Not Found` to avoid ID enumeration.
  - **Multi-Family User Memberships:** User identity (`AppUser`) is separated from family memberships (`FamilyMembership`). A single non-admin user can belong to one or more families, with an independent role (`FAMILY_ADMIN` or `USER`), linked `Person`, and per-module permissions in each family.
  - `ADMIN` (`globalAdmin = true`) — not bound to a single family. Can manage all families, all users across families, link existing users into families, and manage `GLOBAL` additional field definitions. To access or modify a specific family's tree data, the global admin calls `POST /auth/switch-family` (or passes optional `familyId` on `POST /auth/login`) to receive a JWT carrying `activeFamilyId`.
  - `FAMILY_ADMIN` (per-family membership role) — full read/write access to everything within the active family: viewing/updating the family profile, managing memberships and single-family user accounts in that family, managing persons/photos/relationships/tree, running FamTree imports, and managing `FAMILY`-scoped additional field definitions (cannot create/modify/delete `GLOBAL` definitions, create/delete families, or link existing accounts from other families).
  - `USER` (per-family membership role) — granted fine-grained `READ` or `READ_WRITE` access per module (`PERSON`, `PERSON_PII`, `PHOTO`, `RELATIONSHIP`, `TREE`, `ADDITIONAL_FIELD`), mapped to `ACCESS_<MODULE>_READ` and `ACCESS_<MODULE>_WRITE` authorities, strictly scoped to the active family.
  - **Field-Level PII Masking & Lineage-Based Unmasking:**
    - For living persons (`dateOfDeath == null`), sensitive PII fields (`address` masked as `***`, `dateOfBirth` truncated to year-only `yyyy`, and `sensitive` additional fields omitted) are masked by default unless:
      1. The caller holds `ROLE_ADMIN`, `ROLE_FAMILY_ADMIN` (within their family), or `ACCESS_PERSON_PII_READ`.
      2. The target person's `piiVisibility` is `UNMASKED_TO_ALL`.
      3. The caller's active `FamilyMembership` is linked to a `Person` (`personId`) and the target is:
         - **Themselves**,
         - Any **ancestor** (parents, grandparents, and higher),
         - Any **descendant** (children, grandchildren, and deeper),
         - Their own current **`SPOUSE`** (`EX_SPOUSE` remains masked), or
         - A descendant's current **`SPOUSE`** whose `piiVisibility` is `UNMASKED_TO_PARENTS` (`EX_SPOUSE` always remains masked).
    - Deceased persons (`dateOfDeath != null`) are not masked.
    - Every `Person` has a 3-state `piiVisibility` policy: `MASKED` (default), `UNMASKED_TO_PARENTS`, or `UNMASKED_TO_ALL`.
- **Audit Logging & Log Hygiene:** `PiiAuditLogger` logs actor identity, active `familyId`, action, and entity IDs to the `AUDIT.PII` logger whenever person records, trees, or photos are accessed or modified; SQL parameter logging is disabled and exception handlers never log raw PII values.
- **Endpoints:**
  - `POST /auth/login` — authenticate with username/password (and optional `familyId`) and receive a JWT Bearer token, `globalAdmin`, active `role`, `activeFamilyId`, linked `personId`, authorities, and `memberships`. Single-family users auto-select their family; multi-family users receive `activeFamilyId: null` (unless `familyId` was passed) and select a family via `/auth/switch-family`.
  - `POST /auth/switch-family` (any authenticated user) — switch active family (`{"familyId": <id>}` or `{"familyId": null}`) and receive a new JWT carrying `activeFamilyId` and the authorities for that family. Global `ADMIN` can switch to any family; non-admin users can switch to any family they are a member of.
  - `GET /auth/me` — retrieve the authenticated user's profile, active family context, and full `memberships` list.
  - `POST /auth/change-password` — self-service password change (required on first login after admin creation or admin password reset).

### 2. Family Management & Memberships (`ADMIN` & `FAMILY_ADMIN`)

- **Families:**
  - `POST /families` (`ADMIN` only) — create a new family tenant (`name`, optional `description`).
  - `GET /families` (`ADMIN` & `FAMILY_ADMIN`) — list families (paginated; all families for `ADMIN`, active family for `FAMILY_ADMIN`).
  - `GET /families/{id}` (`ADMIN` & `FAMILY_ADMIN`) — get family details (active family only for `FAMILY_ADMIN`).
  - `PUT /families/{id}` (`ADMIN` & `FAMILY_ADMIN`) — update family name/description (active family only for `FAMILY_ADMIN`).
  - `POST /families/{id}/reset` (`ADMIN` & `FAMILY_ADMIN`) — clear all tree data (persons, relationships, photos, change requests, and `FAMILY`-scoped additional fields) for the family and unlink membership `personId` references (`NULL`), while preserving the family, user memberships, and `GLOBAL` additional fields.
  - `DELETE /families/{id}` (`ADMIN` only) — delete an empty family (blocked with `400` if persons, memberships, or family-scoped additional fields still exist).
- **Family Memberships:**
  - `POST /families/{familyId}/memberships` (`ADMIN` only) — link an existing user (by `userId` or `username`) to a family with `FamilyRole` (`FAMILY_ADMIN` or `USER`), optional `personId`, and `controllerAccess`.
  - `GET /families/{familyId}/memberships` (`ADMIN` & `FAMILY_ADMIN` of that family) — list memberships in the family (paginated).
  - `GET /families/{familyId}/memberships/{membershipId}` — get membership details.
  - `PUT /families/{familyId}/memberships/{membershipId}` — update `role`, `personId`, and `controllerAccess`.
  - `PATCH /families/{familyId}/memberships/{membershipId}/controller-access` — update per-module access for `USER` memberships.
  - `DELETE /families/{familyId}/memberships/{membershipId}` — remove a user from the family without deleting their account in other families.

### 3. User Management (`ADMIN` & `FAMILY_ADMIN`)

- `POST /users` — create a new user account with role, `familyId` (required for `USER`/`FAMILY_ADMIN`, must be `null` for `ADMIN`), optional 1-to-1 `personId` link (must belong to the same family), and per-module access levels. `FAMILY_ADMIN` can only create new `USER`/`FAMILY_ADMIN` accounts in their active family.
- `GET /users?familyId=` — list users (paginated; global `ADMIN` can optionally filter by `familyId`, while `FAMILY_ADMIN` sees only users in their active family).
- `GET /users/{id}` — get user details (including `memberships`).
- `PUT /users/{id}` — update user profile, role, active status, linked `personId`, and module access.
- `PATCH /users/{id}/controller-access` — update per-module `READ`/`READ_WRITE` permissions for single-family/active-family `USER` accounts (`ADMIN` and `FAMILY_ADMIN` always have full module access).
- `PATCH /users/{id}/password` — reset/update a user's password (stored with BCrypt) and clear any login lockout.
- `POST /users/{id}/unlock` — unlock a locked user account and reset its failed login attempt counter.
- `DELETE /users/{id}` — delete a user account.
- **Multi-Family Account Protection:** A `FAMILY_ADMIN` cannot modify, reset the password of, or delete a shared `AppUser` account that also belongs to another family — they remove that user from their family via `DELETE /families/{familyId}/memberships/{membershipId}`.
- Deleting a linked `Person` automatically unlinks the associated membership (`person_id` set to `NULL`).

### 4. Person Data & Search

Each person stores basic biographical fields plus optional dynamic additional fields and photos:

- **Basic Information:**
  - `id` — system-generated unique identifier (supports multiple people with the same name).
  - `fullName` (mandatory)
  - `dateOfBirth` (optional, ISO-8601 `yyyy-MM-dd`, year-only `yyyy`, or approximate year `yyyy~`)
  - `dateOfDeath` (optional, ISO-8601 `yyyy-MM-dd`, year-only `yyyy`, or approximate year `yyyy~`)
  - `placeOfBirth` (optional)
  - `sex` (optional: `M` or `F`)
  - `alias` (optional)
  - `address` (optional)
  - `piiVisibility` (default `MASKED`; values: `MASKED`, `UNMASKED_TO_PARENTS`, `UNMASKED_TO_ALL`)
- **Endpoints:**
  - `POST /persons` — create a person (with optional `piiVisibility` and additional field values).
  - `GET /persons/{id}` — retrieve person details including typed additional fields and lightweight photo metadata/URLs.
  - `POST /persons/search` — paginated search accepting a JSON body with `fullName` and `alias` (avoiding PII in URL query strings). Sorting is restricted to `id`, `fullName`, and `alias` unless the caller has `ROLE_ADMIN`, `ROLE_FAMILY_ADMIN`, or `ACCESS_PERSON_PII_READ`.
  - `PUT /persons/{id}` — update person details, `piiVisibility`, and additional field values (modifying `dateOfBirth`, `dateOfDeath`, `address`, `piiVisibility`, or `sensitive` additional fields requires `ACCESS_PERSON_PII_WRITE` or an admin role).
  - `PATCH /persons/me/privacy` — self-service endpoint allowing an authenticated user linked to a `Person` to update their own `piiVisibility` (`MASKED`, `UNMASKED_TO_PARENTS`, or `UNMASKED_TO_ALL`) without requiring `ACCESS_PERSON_WRITE`.
  - `DELETE /persons/{id}` — delete a person and schedule cleanup of any stored photo files.

### 5. User-Defined Additional Fields (`GLOBAL` & `FAMILY` Scopes)

Additional fields attach custom typed attributes to persons, with two scopes:

- **Scopes:**
  - `GLOBAL` (`familyId = null`) — visible to all families (includes seeded `email` and `phone` fields). Only global `ADMIN` users can create, update, or delete `GLOBAL` definitions.
  - `FAMILY` (`familyId` set) — visible only to the owning family. Can be managed by `FAMILY_ADMIN` (or users with `ACCESS_ADDITIONAL_FIELD_WRITE`) in their own family, or by a global `ADMIN` switched into that family.
- **Definition Attributes:** `name` (canonical field key), `displayName` (UI label), `fieldType` (`NUMBER`, `STRING`, `DATE`), `sensitive` (boolean, defaults to `true`), `scope` (`GLOBAL` or `FAMILY`), and `familyId`.
- **Storage & Typing:** Values are persisted as canonical strings in the database and validated/typed in memory via the `AdditionalFieldValue` sealed interface (`BigDecimal`, `String`, `LocalDate`).
- **Endpoints:**
  - `POST /additional-fields` — create a field definition (`scope` defaults to `FAMILY` when in a family context, or `GLOBAL` for an unswitched global `ADMIN`).
  - `GET /additional-fields` — list visible field definitions (`GLOBAL` + active family's `FAMILY` definitions, or `GLOBAL` only for an unswitched global `ADMIN`).
  - `GET /additional-fields/{id}` — get a visible field definition by ID.
  - `PUT /additional-fields/{id}` — update a field definition's `displayName` or `sensitive` flag.
  - `DELETE /additional-fields/{id}` — delete a field definition.

### 6. Person Photos (Optional)

Each person can optionally have at most **one** photo attached (`uk_person_photo_person_id`), with an optional caption (up to 500 characters). Uploading a new photo automatically replaces any existing photo for that person.

- **Storage Approach:** Image binaries are stored outside the database behind a pluggable `PhotoStorage` abstraction (defaulting to `LocalFilePhotoStorage` backed by `PHOTO_STORAGE_DIR` / a container volume, allowing straightforward migration to S3/MinIO later). The database stores only relative storage keys and metadata (`contentType`, `fileSize`, `originalFilename`, `caption`, `primary`, `createdAt`).
- **Validation & Lifecycle:**
  - Supports JPEG, PNG, and WebP (validated by file signature/magic bytes) up to 1 MB and `4096x4096` (16 MP) by default.
  - Stores new files under relative keys (`families/{familyId}/persons/{personId}/{uuid}.{ext}`).
  - Strips EXIF, XMP, and embedded metadata on upload (`PhotoMetadataStripper`) before saving to storage.
  - Uploading a new photo for a person who already has one replaces the old photo record (always marked `primary = true`) and deletes the old file after transaction commit.
  - Transactional file cleanup removes newly stored files if a DB transaction rolls back and deletes removed/replaced files only after transaction commit.
- **Endpoints:**
  - `POST /persons/{personId}/photos` — upload a photo via `multipart/form-data` (`file`, optional `caption`, optional `primary`).
  - `GET /persons/{personId}/photos` — list photo metadata and download URLs for a person.
  - `GET /persons/{personId}/photos/{photoId}` — stream the photo binary with `Content-Type`, `Content-Length`, `ETag`, and `Cache-Control: no-store, private` headers.
  - `PATCH /persons/{personId}/photos/{photoId}/primary` — mark a photo as the person's primary photo.
  - `DELETE /persons/{personId}/photos/{photoId}` — delete photo metadata and remove the underlying file after commit.

### 7. Familial Relationships

Models persons as graph nodes connected by directed parent-child edges and undirected partnership edges:

- **Parent-Child Relationships:**
  - Prevents self-parenting, duplicate links, and ancestor cycles.
  - `POST /relationships/parent-child` — link a parent and child.
  - `DELETE /relationships/parent-child/{id}` — remove a parent-child link.
  - `GET /persons/{personId}/parents` — list a person's parents.
  - `GET /persons/{personId}/children` — list a person's children.
  - `GET /persons/{personId}/siblings` — list persons sharing at least one parent.
- **Partnerships (`SPOUSE` / `EX_SPOUSE`):**
  - Stored with canonical pair ordering (`personA.id < personB.id`) to prevent duplicates, with optional `startDate` and `endDate` validation.
  - `POST /relationships/partnerships` — create a partnership.
  - `PUT` / `PATCH /relationships/partnerships/{id}` — update partnership status or dates.
  - `DELETE /relationships/partnerships/{id}` — delete a partnership.
  - `GET /persons/{personId}/partnerships` — list partnerships involving a person.

### 8. Family Tree Retrieval

- `GET /persons/{personId}/tree?upDepth=&downDepth=` — returns a bounded, multi-generation **flat graph** payload (`rootPersonId`, `upDepth`, `downDepth`, `nodes`, `parentChildEdges`, `partnershipEdges`) centered on the requested person within the active family.
  - Each node includes a relative `generationOffset` (`0` for root, negative for ancestors, positive for descendants).
  - Partners of discovered persons are automatically included at the same generation offset.
  - Defaults to `upDepth=3` and `downDepth=3`, capped at `maxDepth=10` (configurable under `familytree.tree.*`).

### 9. Legacy FamTree Import (`ADMIN` & `FAMILY_ADMIN`)

- `POST /imports/famtree` (`multipart/form-data`: `namFile`, `genFile`, `datFile`, optional `resetBeforeImport=false`) — imports persons, parent-child links, spouse partnerships, and custom `.dat` attributes into the active family. Newly discovered custom fields are created with `scope = FAMILY` for the target family. Passing `resetBeforeImport=true` atomically resets the active family's tree data before importing.

---

## Documentation

All project and module documentation is organized under `docs/`:

- **Architecture (`docs/architecture/`):**
  - [docs/architecture/ERD.md](docs/architecture/ERD.md) — Entity-Relationship Diagram, table/constraint reference, and Liquibase migration history.
  - [docs/architecture/engineering-standards.md](docs/architecture/engineering-standards.md) — Java & Spring Boot coding conventions.
- **Security & Access Control (`docs/security/`):**
  - [docs/security/AUTH.md](docs/security/AUTH.md) — JWT authentication, family context switching, permanent failed-login lockout, and auth configuration.
  - [docs/security/USERS_AND_ROLES.md](docs/security/USERS_AND_ROLES.md) — User accounts, multi-family memberships, roles, module authorities, and endpoint permission matrix.
  - [docs/security/PII_PRIVACY.md](docs/security/PII_PRIVACY.md) — Field-level PII masking, lineage-based unmasking, self-service privacy, and `AUDIT.PII` logging.
  - [docs/security/APPROVALS.md](docs/security/APPROVALS.md) — Admin approval workflow (`/change-requests`) for non-admin edits, relationship links, deletions, and photos.
- **Operations (`docs/operations/`):**
  - [docs/operations/SETUP.md](docs/operations/SETUP.md) — Local setup with Podman Compose, local Maven + PostgreSQL, or in-memory H2.
  - [docs/operations/TODO.md](docs/operations/TODO.md) — Pre-deployment security checklist and planned feature enhancements.
- **Analysis (`docs/analysis/`):**
  - [docs/analysis/GEDCOM_EXPORT_FEASIBILITY.md](docs/analysis/GEDCOM_EXPORT_FEASIBILITY.md) — Feasibility analysis and mapping design for GEDCOM export.

## Running Locally

See [docs/operations/SETUP.md](docs/operations/SETUP.md) for full instructions covering:

1. **Podman Compose (Recommended):** Runs PostgreSQL 16 and the containerized Spring Boot app with persistent volumes for database data and photos.
2. **PostgreSQL in Podman + Local Maven:** Runs PostgreSQL in a container and the app locally with `SPRING_PROFILES_ACTIVE=postgres`.
3. **In-Memory H2 Quick Run:** Runs directly with `.\mvnw.cmd spring-boot:run` (no container runtime required).

Key environment variables (see `.env.example` and `src/main/resources/application.yml`):

- Database: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- Photo storage: `PHOTO_STORAGE_DIR` (default `./data/photos`, `/data/photos` in Compose), `PHOTO_MAX_WIDTH`, `PHOTO_MAX_HEIGHT`, `PHOTO_MAX_PIXELS`
- API & Docs: `SWAGGER_ENABLED` (default `true`), `MAX_PAGE_SIZE` (default `500`)
- Security: `JWT_SECRET`, `JWT_ISSUER`, `JWT_EXPIRATION`, `BOOTSTRAP_ADMIN_ENABLED`, `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_PASSWORD`, `BOOTSTRAP_ADMIN_FULL_NAME`, `BOOTSTRAP_ADMIN_EMAIL`, `LOGIN_MAX_FAILED_ATTEMPTS`
