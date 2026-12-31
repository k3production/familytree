# Family Tree — PII Privacy, Masking & Audit Logging

Covers field-level PII masking for living persons, lineage-based unmasking, self-service privacy controls, write/sort guards, and `AUDIT.PII` logging hygiene.

> **Related Docs:** [Authentication & Login Lockout](AUTH.md) · [Users, Memberships & Roles](USERS_AND_ROLES.md)

---

## 1. What Gets Masked (`PiiMaskingService`)

For **living persons** (`dateOfDeath == null`), sensitive fields are masked in `PersonResponse` and `PersonTreeNodeDto`:

| Field | Unmasked | Masked |
| --- | --- | --- |
| `dateOfBirth` | `1990-05-14` | `1990` (year-only; approximate `1990~` is preserved as `1990~`) |
| `address` | `123 Main St` | `***` (`null` stays `null`) |
| `additionalFields` with `sensitive = true` (e.g., seeded `email`, `phone`) | Included | Omitted from `additionalFields` |

**Deceased persons** (`dateOfDeath != null`) are never masked.

---

## 2. When Living PII Is Unmasked

A living person's PII is returned **unmasked** if **any** of the following holds:

1. **Privileged Caller:** Caller has `ROLE_ADMIN`, `ROLE_FAMILY_ADMIN` (via `ACCESS_PERSON_PII_READ`), or explicit `ACCESS_PERSON_PII_READ`.
2. **Public Visibility:** Target person's `piiVisibility` is `UNMASKED_TO_ALL`.
3. **Lineage-Based Unmasking:** Caller's active `FamilyMembership` is linked to a `Person` (`personId != null`) and the target person is:
   - **Themselves**,
   - Any **ancestor** (parents, grandparents, great-grandparents, etc.),
   - Any **descendant** (children, grandchildren, etc.),
   - Their own current **`SPOUSE`** (`EX_SPOUSE` remains masked), or
   - A descendant's current **`SPOUSE`** whose `piiVisibility` is `UNMASKED_TO_PARENTS` (or `UNMASKED_TO_ALL`). An `EX_SPOUSE` always remains masked.

---

## 3. `PiiVisibility` Modes & Self-Service Privacy

Every `Person` has a `piiVisibility` policy (default `MASKED`):
- `MASKED` — masked to non-privileged users outside direct lineage / active spouse.
- `UNMASKED_TO_PARENTS` — additionally unmasked to the person's current spouse's ancestors (parents-in-law, grandparents-in-law, etc.).
- `UNMASKED_TO_ALL` — unmasked to all authenticated members of the same family with `ACCESS_PERSON_READ`.

A user linked to a `Person` in their active family can update their own visibility without `ACCESS_PERSON_WRITE` or `ACCESS_PERSON_PII_WRITE`:
```json
PATCH /persons/me/privacy
Authorization: Bearer <jwt>
Content-Type: application/json

{ "piiVisibility": "UNMASKED_TO_PARENTS" }
```

---

## 4. Write, Sort & Photo Visibility Guards

- **PII Write Guard (`PUT /persons/{id}`):** Modifying `dateOfBirth`, `dateOfDeath`, `address`, `piiVisibility`, or adding/updating/deleting any `sensitive = true` additional field requires `ACCESS_PERSON_PII_WRITE` (or an admin role); otherwise returns `403 Forbidden`.
- **Search Sort Guard (`POST /persons/search`):**
  - Standard callers (`ACCESS_PERSON_READ` only): sorting restricted to `id`, `fullName`, `alias`.
  - Full PII callers (`ACCESS_PERSON_PII_READ` or admin): may also sort by `dateOfBirth`, `dateOfDeath`, `placeOfBirth`, `sex`, `address`.
  - Disallowed sort fields return `400 Bad Request`.
- **Photo Visibility in `PersonResponse`:** `photos` is populated only when the caller has `ROLE_ADMIN` or `ACCESS_PHOTO_READ`; otherwise returned empty.

---

## 5. Audit Logging & Log Hygiene (`AUDIT.PII`)

`PiiAuditLogger` logs structured audit entries to the `AUDIT.PII` SLF4J logger on person, search, tree, and photo access or mutation:
```text
actor=jane.doe(id=5) familyId=1 action=READ personId=42
actor=jane.doe(id=5) familyId=1 action=TREE_READ rootPersonId=42 count=12 personIds=[...]
```
- Logs only actor identity, active `familyId` (or `global`), action name, and entity IDs — **never** raw PII values.
- Search uses `POST /persons/search` (JSON body) to keep PII out of URL query strings and web access logs.
- `org.hibernate.SQL` and `org.hibernate.orm.jdbc.bind` remain at `WARN` so SQL bind parameters are never logged.
