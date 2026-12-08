# Family Tree Backend API

A Java 25 / Spring Boot 3.5 REST API modular monolith for managing family tree records, dynamic person attributes, photos, familial relationships, multi-generation tree graphs, and role/module-based access control.

## Tech Stack & Architecture

- **Runtime & Framework:** Java 25 (with Virtual Threads enabled), Spring Boot 3.5.16 (`Web`, `Data JPA`, `Validation`, `Security`, `OAuth2 Resource Server`).
- **Persistence & Migrations:** Dual-mode database support:
  - **PostgreSQL 16** (recommended, via the `postgres` Spring profile and `compose.yaml`).
  - **H2 (in-memory, PostgreSQL compatibility mode)** as the default profile for quick local development (with `/h2-console` enabled).
  - Schema versioning managed by **Liquibase** (`001-init.yaml`, `002-add-person-photos.yaml`, `003-add-users.yaml`) with `hibernate.ddl-auto=validate` and `open-in-view=false`.
- **Mapping & Error Handling:** MapStruct + Lombok for DTO mapping; centralized RFC 9457 `ProblemDetail` error responses (`GlobalExceptionHandler` and `ProblemDetailSecurityHandlers`).
- **Testing:** JUnit 5 unit/slice tests and PostgreSQL Testcontainers integration tests (`FamilytreeIntegrationIT`).

### Package Structure (`com.id.k3.familytree`)

| Package           | Responsibility                                                                                                                            |
| ----------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| `person`          | Person CRUD, JPA Specification-based paginated search, and person additional-field values.                                                |
| `additionalfield` | User-defined additional field definitions (`NUMBER`, `STRING`, `DATE`) and typed in-memory parsing (`AdditionalFieldValue`).              |
| `photo`           | Optional person photo uploads, magic-byte validation, pluggable `PhotoStorage` (`LocalFilePhotoStorage`), and transactional file cleanup. |
| `relationship`    | Parent-child links, partnerships (`SPOUSE`, `EX_SPOUSE`), sibling queries, cycle prevention, and bounded multi-generation tree traversal. |
| `security`        | Stateless HS256 JWT authentication (`/auth/login`, `/auth/me`) and security exception handling.                                           |
| `user`            | Admin-only user management, per-module access permissions, and initial admin bootstrap seeding.                                           |
| `config`          | Spring Security configuration and typed `@ConfigurationProperties` (`tree`, `photo`, `jwt`, `bootstrap-admin`).                           |
| `common`          | Shared domain exceptions and global RFC 9457 `ProblemDetail` exception handler.                                                           |

---

## Core Functions & API Overview

### 1. Authentication & Authorization

All endpoints except `POST /auth/login` (and `/h2-console/**` only when running in `default`, `local`, or `dev` profile with `spring.h2.console.enabled=true`) require a valid JWT Bearer token (`Authorization: Bearer <token>`).

- **Token Issuance:** Stateless HS256 JWTs signed with a configurable secret (`JWT_SECRET`, default expiration `PT1H`).
- **Bootstrap Admin:** On startup, `AdminBootstrapRunner` seeds an initial `ADMIN` account if `BOOTSTRAP_ADMIN_ENABLED=true` and no `ADMIN` user exists yet.
- **Roles & Module Permissions:**
  - `ADMIN` — full access to all endpoints, including user management and unmasked person PII.
  - `USER` — granted fine-grained `READ` or `READ_WRITE` access per module (`PERSON`, `PERSON_PII`, `PHOTO`, `RELATIONSHIP`, `TREE`, `ADDITIONAL_FIELD`), mapped to `ACCESS_<MODULE>_READ` and `ACCESS_<MODULE>_WRITE` authorities.
  - **Field-Level PII Masking:** Unless the caller holds `ROLE_ADMIN` or `ACCESS_PERSON_PII_READ`, person responses mask `address` (`***`) and return `dateOfBirth` as year-only (`yyyy`).
- **Audit Logging & Log Hygiene:** `PiiAuditLogger` logs actor identity, action, and entity IDs to the `AUDIT.PII` logger whenever person records, trees, or photos are accessed or modified; SQL parameter logging is disabled and exception handlers never log raw PII values.
- **Endpoints:**
  - `POST /auth/login` — authenticate with username/password and receive a JWT Bearer token, role, and authorities.
  - `GET /auth/me` — retrieve the authenticated user's profile and module access settings.

### 2. User Management (`ADMIN` Only)

- `POST /users` — create a user with role and per-module access levels.
- `GET /users` — list users (paginated).
- `GET /users/{id}` — get user details.
- `PUT /users/{id}` — update user profile, role, active status, and module access.
- `PATCH /users/{id}/controller-access` — update per-module `READ`/`READ_WRITE` permissions.
- `PATCH /users/{id}/password` — reset/update a user's password (stored with BCrypt).
- `DELETE /users/{id}` — delete a user.

### 3. Person Data & Search

Each person stores basic biographical fields plus optional dynamic additional fields and photos:

- **Basic Information:**
  - `id` — system-generated unique identifier (supports multiple people with the same name).
  - `fullName` (mandatory)
  - `dateOfBirth` (mandatory, ISO-8601 `yyyy-MM-dd`)
  - `placeOfBirth` (mandatory)
  - `sex` (optional: `M` or `F`)
  - `alias` (optional)
  - `address` (optional)
- **Endpoints:**
  - `POST /persons` — create a person (with optional additional field values).
  - `GET /persons/{id}` — retrieve person details including typed additional fields and lightweight photo metadata/URLs.
  - `POST /persons/search` — paginated search accepting a JSON body with `fullName` and `alias` (avoiding PII in URL query strings).
  - `PUT /persons/{id}` — update person details and additional field values.
  - `DELETE /persons/{id}` — delete a person and schedule cleanup of any stored photo files.

### 4. User-Defined Additional Fields

Users can define custom attributes attached to persons:

- **Definition Attributes:** `name` (canonical field key), `displayName` (UI label), and `type` (`NUMBER`, `STRING`, `DATE`).
- **Storage & Typing:** Values are persisted as canonical strings in the database and validated/typed in memory via the `AdditionalFieldValue` sealed interface (`BigDecimal`, `String`, `LocalDate`).
- **Endpoints:**
  - `POST /additional-fields` — create a field definition.
  - `GET /additional-fields` — list all field definitions.
  - `GET /additional-fields/{id}` — get a field definition by ID.
  - `PUT /additional-fields/{id}` — update a field definition.
  - `DELETE /additional-fields/{id}` — delete a field definition.

### 5. Person Photos (Optional)

Each person can optionally have one or more photos attached, with an optional caption (up to 500 characters) and a primary photo flag.

- **Storage Approach:** Image binaries are stored outside the database behind a pluggable `PhotoStorage` abstraction (defaulting to `LocalFilePhotoStorage` backed by `PHOTO_STORAGE_DIR` / a container volume, allowing straightforward migration to S3/MinIO later). The database stores only relative storage keys and metadata (`contentType`, `fileSize`, `originalFilename`, `caption`, `primary`, `createdAt`).
- **Validation & Lifecycle:**
  - Supports JPEG, PNG, and WebP (validated by file signature/magic bytes) up to 1 MB by default.
  - Strips EXIF, XMP, and embedded metadata on upload (`PhotoMetadataStripper`) before saving to storage.
  - The first uploaded photo for a person is automatically marked primary; deleting the primary photo automatically promotes the next oldest remaining photo.
  - Transactional file cleanup removes newly stored files if a DB transaction rolls back and deletes removed files only after transaction commit.
- **Endpoints:**
  - `POST /persons/{personId}/photos` — upload a photo via `multipart/form-data` (`file`, optional `caption`, optional `primary`).
  - `GET /persons/{personId}/photos` — list photo metadata and download URLs for a person.
  - `GET /persons/{personId}/photos/{photoId}` — stream the photo binary with `Content-Type`, `Content-Length`, `ETag`, and `Cache-Control: no-store, private` headers.
  - `PATCH /persons/{personId}/photos/{photoId}/primary` — mark a photo as the person's primary photo.
  - `DELETE /persons/{personId}/photos/{photoId}` — delete photo metadata and remove the underlying file after commit.

### 6. Familial Relationships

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

### 7. Family Tree Retrieval

- `GET /persons/{personId}/tree?upDepth=&downDepth=` — returns a bounded, multi-generation **flat graph** payload (`rootPersonId`, `upDepth`, `downDepth`, `nodes`, `parentChildEdges`, `partnershipEdges`) centered on the requested person.
  - Each node includes a relative `generation` offset (`0` for root, negative for ancestors, positive for descendants).
  - Partners of discovered persons are automatically included at the same generation offset.
  - Defaults to `upDepth=3` and `downDepth=3`, capped at `maxDepth=10` (configurable under `familytree.tree.*`).

---

## Running Locally

See [SETUP.md](SETUP.md) for full instructions covering:

1. **Podman Compose (Recommended):** Runs PostgreSQL 16 and the containerized Spring Boot app with persistent volumes for database data and photos.
2. **PostgreSQL in Podman + Local Maven:** Runs PostgreSQL in a container and the app locally with `SPRING_PROFILES_ACTIVE=postgres`.
3. **In-Memory H2 Quick Run:** Runs directly with `.\mvnw.cmd spring-boot:run` (no container runtime required).

Key environment variables (see `.env.example` and `src/main/resources/application.yml`):

- Database: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- Photo storage: `PHOTO_STORAGE_DIR` (default `./data/photos`, `/data/photos` in Compose)
- Security: `JWT_SECRET`, `JWT_ISSUER`, `JWT_EXPIRATION`, `BOOTSTRAP_ADMIN_ENABLED`, `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_PASSWORD`
