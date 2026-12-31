# Project Guardrails

## 1. Mandatory Plan-First Workflow (Approval Required)

- **Never start implementation without explicit user approval.**
- Before creating, editing, or deleting project files or running mutating commands for any feature, bug fix, refactor, or configuration change, **always**:
  1. Research the codebase as needed (read-only exploration only).
  2. Present a clear, concise **implementation plan** for the user to review (scope, affected files, design decisions, and verification steps).
  3. **Stop and wait** for the user's explicit approval (e.g., "proceed", "approved", "go ahead") before writing code or modifying files.
- Only skip the planning step if the user is asking a pure read-only question or explicitly instructs you to execute immediately without a plan.

## 2. Build, Dependencies & Migration Safety

- **Maven Wrapper Only:** Always use `./mvnw` (or `.\mvnw.cmd` on Windows), never a globally installed `mvn`.
- **Verify Before Finishing:** Always run `./mvnw test-compile` and execute relevant `*Test` unit/slice tests (`./mvnw test -Dtest=ClassName`) before completing any code change.
- **No Unapproved Dependencies:** Do not modify `pom.xml` to add or change dependencies without explicit user confirmation. Prefer standard Java 25 APIs and existing Spring Boot starters first.
- **Immutable Liquibase Migrations:** Never modify already-committed changelogs in `src/main/resources/db/changelog/`. Always create a new numbered changelog file and register it in `db.changelog-master.yaml`. Keep `spring.jpa.hibernate.ddl-auto=validate` and `spring.jpa.open-in-view=false`.
- **Minimal Diffs:** Keep edits strictly scoped to the approved plan. Do not reformat or refactor unrelated files.

## 3. Multi-Tenancy, Access Control & PII Privacy

- **Strict Family Tenant Isolation:** Every family-scoped query or mutation must enforce `activeFamilyId` via `FamilyContextService.requireCurrentFamilyId()`. Cross-family lookups must return `404 Not Found` (never `403`) to avoid ID enumeration.
- **Role & Multi-Family Account Boundaries:** Never bypass `@PreAuthorize` or `AppJwtAuthenticationConverter` live DB authority checks. Preserve `FAMILY_ADMIN` vs. global `ADMIN` boundaries (a `FAMILY_ADMIN` must not mutate multi-family `AppUser` accounts, manage `GLOBAL` additional fields, or link existing users from other families).
- **PII Masking & Audit Logging:** Any endpoint returning `Person` or tree data must pass through `PiiMaskingService` (preserving living-person masking, lineage unmasking, and `sensitive` additional-field filtering) and emit `PiiAuditLogger` (`AUDIT.PII`) entries.
- **Log & URL Hygiene:** Never pass PII in URL query strings (use POST request bodies such as `POST /persons/search`), never log raw PII values, and keep Hibernate SQL parameter logging disabled (`WARN`).

## 4. Data, Media & Graph Invariants

- **Keep Binaries Out of the Database:** Never store photos or files as `BYTEA`/BLOB columns. Always use the `PhotoStorage` interface with generated relative keys, magic-byte validation, EXIF/metadata stripping, and transactional `AFTER_COMMIT` / `AFTER_ROLLBACK` file cleanup.
- **Preserve Domain Invariants:** Enforce same-family references on relationships and memberships, prevent parent-child cycles and self-parenting, maintain canonical `person_a_id < person_b_id` ordering on partnerships, and respect the single-photo-per-person constraint (`uk_person_photo_person_id`).

## 5. Security Hygiene & Documentation Sync

- **Secrets & Proxy Headers:** Never hardcode real credentials or production secrets; externalize all secrets via environment variables. Never trust raw `X-Forwarded-For` headers directly (use Spring's `server.forward-headers-strategy` if client IP resolution behind a reverse proxy is needed).
- **Keep Documentation in Sync (`docs/`):**
  - Store all project and module documentation in `docs/` (only `readme.md` and `AGENTS.md` remain at the repository root).
  - **Keep Docs Agent-Sized:** Every document in `docs/` must stay concise and focused on a single module or concern — target **≤ 200 lines / ≤ 15 KB** (hard ceiling **≤ 250 lines / ≤ 20 KB**) so agents can read it cleanly without wasting context. If a document grows past the ceiling, split it into smaller topic-focused files in `docs/` and update the Documentation index in [readme.md](readme.md).
  - Whenever a module is updated, update its corresponding document in `docs/` (e.g., [docs/security/AUTH.md](docs/security/AUTH.md), [docs/security/USERS_AND_ROLES.md](docs/security/USERS_AND_ROLES.md), [docs/security/PII_PRIVACY.md](docs/security/PII_PRIVACY.md), [docs/architecture/ERD.md](docs/architecture/ERD.md), [docs/operations/SETUP.md](docs/operations/SETUP.md), [docs/operations/TODO.md](docs/operations/TODO.md), and [readme.md](readme.md)).
  - If no document exists yet for the module being modified, create one in the appropriate `docs/` subfolder (`architecture/`, `security/`, `operations/`, `analysis/`) following the concise structure of [docs/security/AUTH.md](docs/security/AUTH.md) / [docs/security/PII_PRIVACY.md](docs/security/PII_PRIVACY.md) and link it from [readme.md](readme.md).

## 6. Engineering Standards

- Follow the project's detailed Java & Spring Boot coding conventions in [docs/architecture/engineering-standards.md](docs/architecture/engineering-standards.md) (constructor injection, `record` DTOs, MapStruct, RFC 9457 `ProblemDetail`, `java.time`, and Virtual Threads best practices).
