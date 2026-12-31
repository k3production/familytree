# GEDCOM Export — Feasibility Analysis

Evaluates exporting a family's tree data from **Family Tree** into standard GEDCOM format.

> **Related Docs:** [ERD](../architecture/ERD.md) · [PII Privacy & Masking](../security/PII_PRIVACY.md) · [TODO](../operations/TODO.md)

---

## 1. Verdict

**Highly feasible (low-to-medium effort, zero new Maven dependencies).**

GEDCOM is a plain-text, line-oriented hierarchical format (`<level> [@xref@] <TAG> [value]`). A spec-compliant serializer can be implemented in pure Java 25 without adding third-party libraries to `pom.xml`.

- **Recommended target:** **GEDCOM 5.5.1 (UTF-8)** for widest compatibility across Ancestry, MyHeritage, Gramps, FamilySearch, Webtrees, MacFamilyTree, and GEDCOM 7.0 importers.
- **Future option:** **GEDCOM 7.0 / GEDZIP (`.gdz`)** if bundled photo exports are needed later.

---

## 2. Domain Model Mapping

| Family Tree Model | GEDCOM Mapping | Notes / Edge Cases |
| --- | --- | --- |
| `Person` | `0 @I<id>@ INDI` | Stable cross-reference ID per person. |
| `fullName` | `1 NAME <fullName>` | Single `full_name` string (no given/surname split); omitting guessed `/Surname/` slashes is valid GEDCOM and safer for Indonesian/Balinese naming conventions. |
| `alias` | `1 NICK <alias>` (or `1 NAME <alias>` + `2 TYPE aka`) | Direct 1:1 mapping. |
| `sex` | `1 SEX M` / `1 SEX F` | Omit (or emit `U`) when `null`. |
| `dateOfBirth` / `dateOfDeath` | `1 BIRT` / `1 DEAT` + `2 DATE ...` | `1938-05-03` → `3 MAY 1938`; `1927` → `1927`; `1990~` → `ABT 1990` (native GEDCOM match). |
| `placeOfBirth` | `2 PLAC <placeOfBirth>` under `1 BIRT` | Direct 1:1 mapping. |
| `place_of_death` (additional field) | `2 PLAC <value>` under `1 DEAT` | Recognized when present (created by FamTree import). |
| `address` | `1 RESI` + `2 ADDR <address>` | Split multi-line values using `3 CONT`. |
| `email`, `phone` (seeded fields) | `1 EMAIL` / `1 PHON` | Standard GEDCOM tags. |
| Other `AdditionalFieldValue`s | `1 FACT <value>` + `2 TYPE <displayName>` | Preserves arbitrary custom fields without non-standard `_` tags. |
| `PartnershipRelationship` + `ParentChildRelationship` | `0 @F<n>@ FAM` (`HUSB`, `WIFE`, `CHIL`, `MARR`, `DIV`) + `FAMS` / `FAMC` on `INDI` | Requires graph-to-`FAM` synthesis (see §3). |
| `PersonPhoto` | Omitted in Phase 1 (`.ged`); `1 OBJE` + `2 FILE` in Phase 2 (`.gdz` ZIP) | Plain `.ged` cannot embed binaries directly. |

---

## 3. Graph-to-`FAM` Translation

The database stores graph edges (`parent_child_relationship` and `partnership_relationship`), whereas GEDCOM groups parents and children into `FAM` unit records:

1. **Partnerships first:** Each `PartnershipRelationship` creates a `FAM` record (`HUSB`/`WIFE` assigned by `sex`, fallback to `personA`/`personB`), with `1 MARR` + `2 DATE` for `startDate` and `1 DIV Y` + `2 DATE` when `status == EX_SPOUSE`.
2. **Attach children:** Group each child's parents from `ParentChildRelationship`:
   - Two parents with an existing `FAM` → add `1 CHIL @I<childId>@` to that `FAM`.
   - Two parents with no partnership record → synthesize a `FAM` without `MARR` and attach `CHIL`.
   - Single known parent → synthesize a single-parent `FAM` and attach `CHIL`.
   - More than two parents (e.g., biological + adoptive) → emit multiple `1 FAMC @F...@` links on the child's `INDI` record (natively supported by GEDCOM).

---

## 4. Security, Multi-Tenancy & Performance

- **Tenant isolation:** Query strictly by `FamilyContextService.requireCurrentFamilyId()`.
- **Access control:** Restrict `GET /exports/gedcom` to `ROLE_ADMIN` and `ROLE_FAMILY_ADMIN` initially (matching `POST /imports/famtree`), and emit a `PiiAuditLogger` (`AUDIT.PII`) entry (`action=EXPORT_GEDCOM`, family ID, count/IDs).
- **Optional privacy mode:** Support a `maskLiving=true` query parameter that runs every `Person` through `PiiMaskingService` before serialization so admins can export a shareable, privacy-safe `.ged` file.
- **Query & streaming efficiency:** Batch-load family persons, additional fields, parent-child links, and partnerships in 4 queries (avoiding N+1) and stream via `StreamingResponseBody` (`text/plain; charset=UTF-8`, `Content-Disposition: attachment`).

---

## 5. Phased Implementation Outline

- **Phase 1 (Core `.ged` export):** `ExportController`, `GedcomExportService`, `GedcomDateFormatter` / `GedcomWriter`, optional `maskLiving` flag, unit + integration tests.
- **Phase 2 (Optional `.gdz` / GEDZIP with photos):** Stream a ZIP archive containing `gedcom.ged` plus stripped photo files from `PhotoStorage` referenced by `1 OBJE` / `2 FILE`.
