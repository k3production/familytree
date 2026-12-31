# Family Tree — Authentication & Login Lockout

Covers stateless JWT authentication, live authority resolution, family context switching, permanent failed-login lockout, security error responses, and auth configuration.

> **Related Docs:** [Users, Memberships & Roles](USERS_AND_ROLES.md) · [PII Privacy & Masking](PII_PRIVACY.md)

---

## 1. Request Authentication Flow

```mermaid
flowchart LR
    Client["Client"] -->|"POST /auth/login"| Auth["AuthController"]
    Auth -->|"Signed HS256 JWT\n(sub, activeFamilyId)"| Client
    Client -->|"Authorization: Bearer <JWT>"| Filter["Spring Security\nJWT Filter"]
    Filter -->|"Verify signature & expiry"| Converter["AppJwtAuthenticationConverter"]
    Converter -->|"Load live AppUser &\nFamilyMembership from DB"| MethodSec["@PreAuthorize"]
    MethodSec -->|"Require activeFamilyId"| Service["Domain Services"]
```

### Public vs. Authenticated Endpoints
All endpoints require `Authorization: Bearer <token>` **except**:
- `POST /auth/login`
- `/v3/api-docs`, `/v3/api-docs/**`, `/v3/api-docs.yaml` (when `SWAGGER_ENABLED=true`)
- `/swagger-ui.html`, `/swagger-ui/**` (when `SWAGGER_ENABLED=true`)
- `/h2-console/**` (only in `default`, `local`, or `dev` profile when `spring.h2.console.enabled=true`)

---

## 2. JWT Structure & Live Authority Resolution

Tokens are signed with **HMAC-SHA256 (`HS256`)** using `JWT_SECRET` and expire after `JWT_EXPIRATION` (default `PT1H`). Claims:
- `iss` (`familytree`), `sub` (normalized username), `iat`, `exp`
- `role` (`ADMIN`, `FAMILY_ADMIN`, or `USER`), `authorities` (sorted list at issuance)
- `activeFamilyId` (present when a family is active; omitted otherwise)

**Immediate Enforcement:** On every request, `AppJwtAuthenticationConverter` calls `AppUserDetailsService.loadForJwt(sub, activeFamilyId)` to load the live `AppUser` and `FamilyMembership` from the database:
- Disabled account (`enabled = false`) → `401 Unauthorized` immediately.
- Removed membership for `activeFamilyId` → `403 Forbidden` immediately.
- Changed `FamilyRole` or `controllerAccess` → takes effect immediately.
- Temporary/permanent `locked` flag is **not** checked on existing JWTs, so unauthenticated attackers cannot kick out active sessions.

---

## 3. Auth Endpoints

### `POST /auth/login`
Authenticates credentials and optionally selects an initial `familyId`:
```json
{ "username": "jane.doe", "password": "secretPassword123", "familyId": 1 }
```
When `familyId` is **omitted**:
- **Single-family user:** Auto-selects their only family.
- **Multi-family user** (or 0 memberships): Returns `activeFamilyId: null` and only `["ROLE_USER"]`; call `POST /auth/switch-family` next.
- **Global `ADMIN`:** Returns `activeFamilyId: null`, `globalAdmin: true`, `role: "ADMIN"`.

When `familyId` **is provided**: global `ADMIN` must target an existing family (`404` otherwise); non-admins must hold a membership in that family (`403` otherwise).

### `POST /auth/switch-family`
Authenticated endpoint to switch `activeFamilyId` and issue a fresh JWT:
```json
{ "familyId": 2 }
```
Pass `{"familyId": null}` (or empty body) to clear the active family context.

### `GET /auth/me`
Returns the authenticated user's `UserResponse`, including active family context, lockout fields, `mustChangePassword`, and full `memberships` list.

### `POST /auth/change-password`
Authenticated self-service endpoint to rotate the caller's own password:
```json
{ "currentPassword": "tempPassword123", "newPassword": "newStrongPassword456" }
```
Validates `currentPassword` (`400` if incorrect or identical to `newPassword`), updates the BCrypt hash, clears `mustChangePassword = false`, and returns `204 No Content`.

---

## 4. First-Login Password Rotation (`mustChangePassword`)

- **Triggered on admin-assigned passwords:** `POST /users` and `PATCH /users/{id}/password` automatically set `must_change_password = true` (startup bootstrap admin remains `false` for now — see [TODO.md](../operations/TODO.md)).
- **Client signal:** Both `AuthTokenResponse` (from `/auth/login`) and `UserResponse` expose `mustChangePassword`.
- **Server-side enforcement (`PasswordChangeRequiredFilter`):** While `mustChangePassword == true`, authenticated requests to any endpoint other than `POST /auth/change-password` and `GET /auth/me` are blocked with **`403 Forbidden`** (`ProblemDetail` with `code: "PASSWORD_CHANGE_REQUIRED"`). Once rotated, the existing JWT immediately regains normal access via live DB loading.

---

## 5. Failed-Login Account Lockout & Admin Unlock

- **Tracking (`LoginAttemptService`):** Each `BadCredentialsException` on `POST /auth/login` increments `failed_login_attempts`. Once `failed_login_attempts >= maxFailedAttempts` (default `5`), `locked` is set to `true` and `locked_at` is set to `Instant.now()`.
- **Permanent Lockout:** While `locked == true`, `AppUserDetails.isAccountNonLocked()` returns `false` and `POST /auth/login` fails immediately (before BCrypt) with **`423 Locked`**. Lockout does **not** auto-expire.
- **Reset on Success:** A successful login before lock resets `failed_login_attempts = 0`.
- **Admin Unlock:** Admins unlock accounts via **`POST /users/{id}/unlock`** (resets `failed_login_attempts = 0`, `locked = false`, `locked_at = null`, returning `UserResponse`). Password reset via `PATCH /users/{id}/password` also clears lockout.
- **Visibility:** `UserResponse` exposes `failedLoginAttempts`, `locked`, and `lockedAt`.
- **Last Global `ADMIN` Recovery:** Keep a backup global `ADMIN` in production. If the sole global `ADMIN` is locked out, recover directly in SQL:
  ```sql
  UPDATE app_user SET locked = FALSE, failed_login_attempts = 0, locked_at = NULL WHERE username = 'admin';
  ```

---

## 6. Security Error Responses (RFC 9457 `ProblemDetail`)

| HTTP Status | Typical Cause |
| --- | --- |
| `401 Unauthorized` | Missing/invalid/expired JWT, bad credentials, or disabled account. |
| `403 Forbidden` | Missing role/authority, `PASSWORD_CHANGE_REQUIRED`, switching to a non-member family, or `FAMILY_ADMIN` crossing tenant/multi-family boundaries. |
| `400 Bad Request` | No active family selected (`activeFamilyId == null`), invalid sort field, or invalid admin mutation. |
| `404 Not Found` | Resource missing or belongs to another family (cross-family isolation). |
| `409 Conflict` | Duplicate username/email, duplicate membership, or `personId` already linked. |
| `423 Locked` | Account is locked (`locked == true`) after too many failed login attempts; requires admin unlock. |

---

## 7. Security Environment Variables

| Env Var | Spring Property | Default | Purpose |
| --- | --- | --- | --- |
| `JWT_SECRET` | `familytree.security.jwt.secret` | Dev placeholder (≥32B) | HS256 signing secret (**replace in prod**). |
| `JWT_ISSUER` | `familytree.security.jwt.issuer` | `familytree` | JWT `iss` claim. |
| `JWT_EXPIRATION` | `familytree.security.jwt.expiration` | `PT1H` | ISO-8601 token lifetime. |
| `BOOTSTRAP_ADMIN_ENABLED` | `familytree.security.bootstrap-admin.enabled` | `true` | Seed initial global admin if none exists. |
| `BOOTSTRAP_ADMIN_USERNAME` | `familytree.security.bootstrap-admin.username` | `admin` | Bootstrap admin username. |
| `BOOTSTRAP_ADMIN_PASSWORD` | `familytree.security.bootstrap-admin.password` | `admin123` | Bootstrap admin password (**replace in prod**). |
| `BOOTSTRAP_ADMIN_FULL_NAME` | `familytree.security.bootstrap-admin.full-name` | `System Administrator` | Bootstrap admin display name. |
| `BOOTSTRAP_ADMIN_EMAIL` | `familytree.security.bootstrap-admin.email` | `admin@familytree.local` | Bootstrap admin email. |
| `LOGIN_MAX_FAILED_ATTEMPTS` | `familytree.security.login-protection.max-failed-attempts` | `5` | Consecutive failed logins before permanent lock. |
| `SWAGGER_ENABLED` | `springdoc.api-docs.enabled` / `swagger-ui.enabled` | `true` | Publicly expose OpenAPI / Swagger UI. |
