# MedFinder — Stage 2.1: Independent Security and Importer Audit

**Recommendation:** **`APPROVED AFTER SPECIFIED FIXES`**

*(One **MEDIUM** rollback-ordering issue was found in `IMPORT_INSTRUCTIONS.md`; all SQL migration, importer, security, and CSV checks passed.)*

---

## 1. Password and Authentication Compatibility — `PASS`

- **Hashing (`PasswordUtil.java`):** Uses `PBKDF2WithHmacSHA256`, `120,000` iterations, `16`-byte (`128`-bit) `SecureRandom` salt, and `256`-bit derived key, stored as `pbkdf2_sha256$<iterations>$<base64Salt>$<base64Hash>` and verified in constant time via `MessageDigest.isEqual()`.
- **Importer Compatibility (`PrototypeSeedImporter.java`):** `hashRandomSecret()` generates 32 `SecureRandom` bytes (Base64URL-encoded) per pharmacy and hashes via `PasswordUtil.hashPassword(...)` without logging passwords or hashes.
- **Single Auth Entry Point (`UserRepository.authenticate`):** Every login path (`AuthController` -> `AuthService.login` / `loginCustomer` / `loginPharmacy` -> `UserRepository.authenticate`) passes through `UserRepository.authenticate(...)`, which selects `is_prototype` and returns `null` if `rs.getBoolean("is_prototype")` is `true`.

---

## 2. Prototype Account Isolation — `PASS`

- Existing `CUSTOMER` and `PHARMACY` accounts default to `is_prototype = FALSE` and are unaffected.
- All `170` prototype `users` rows receive unique `proto_<id>` usernames (max `28 <= 100` chars), unique `proto.<id>@medfinder-prototype.invalid` emails (max `56 <= 255` chars), `is_prototype = TRUE`, and random unshared PBKDF2 hashes.
- Prototype accounts cannot authenticate or obtain `TokenService` bearer tokens.

---

## 3. Importer Idempotency and Transaction Safety — `PASS` (with 1 `LOW` note)

- **Single Transaction:** `PrototypeSeedImporter.importAll(...)` sets `conn.setAutoCommit(false)`, commits only after pharmacies, medicines, and inventory succeed, and rolls back on any error.
- **No Orphaned Users:** `importPharmacies` checks `SELECT pharmacy_id FROM pharmacies WHERE external_id = ?` *before* inserting into `users` or `pharmacies`.
- **Medicine Deduplication:** `importMedicines` checks `WHERE external_code = ? OR LOWER(medicine_name) = LOWER(?)`, reusing existing real medicines without overwriting them.
- **Inventory `ON CONFLICT` Target:** `INSERT INTO inventory ... ON CONFLICT (pharmacy_id, medicine_id) DO NOTHING` matches `CONSTRAINT uq_inventory_pharmacy_medicine UNIQUE (pharmacy_id, medicine_id)` in `schema.sql`.
- **`LOW` Finding — Mocked JDBC Only:** `PrototypeSeedImporterTest` (`7/7` passing) uses `java.lang.reflect.Proxy` mocks rather than a live PostgreSQL instance (by design, to avoid touching Supabase).

---

## 4. Migration Compatibility — `PASS`

- `001_add_prototype_seed_support.sql` uses `ADD COLUMN IF NOT EXISTS`, `pg_constraint` existence guards before `ADD CONSTRAINT`, and `CREATE INDEX IF NOT EXISTS`—safe to rerun.
- All new columns are nullable or have safe `DEFAULT FALSE` values; existing valid records satisfy `chk_pharmacies_latitude_range` and `chk_pharmacies_longitude_range`.
- `schema.sql` accurately reflects all new columns, constraints, and indexes.

---

## 5. Data Correctness — `PASS`

Verified across `pharmacies_prototype.csv`, `medicines_prototype.csv`, and `inventory_prototype.csv`:
- **Counts:** `170` pharmacies, `40` medicines, `1,700` inventory records.
- **Uniqueness & FKs:** `170/170` unique sanitized usernames and synthetic emails; `0` duplicate `external_id` or `medicine_code`; `0` orphan inventory references; `100%` marked `PROTOTYPE_ESTIMATE`.
- **Phones & Coordinates:** `official:lima-pharmacy` primary (`+251 968 583 605`, `16 <= 30`) and secondary (`+251 911 878 381`, `16 <= 60`) phones fit cleanly without truncation; all `170` coordinates are within `[-90, 90]` / `[-180, 180]`.

---

## 6. Rollback Safety — `MEDIUM` Finding

- **Finding (`MEDIUM`) in `IMPORT_INSTRUCTIONS.md` Section 5:**
  `reservations.pharmacy_id` references `pharmacies(pharmacy_id) ON DELETE RESTRICT` (`schema.sql` line 80). If any customer places a test reservation against a prototype pharmacy after import, `DELETE FROM pharmacies WHERE is_prototype = TRUE;` in `IMPORT_INSTRUCTIONS.md` will fail with a foreign-key violation.
- **Required Fix:** Before `DELETE FROM pharmacies WHERE is_prototype = TRUE;`, delete reservations referencing prototype pharmacies (which cascades to `reservation_items`):
  ```sql
  DELETE FROM reservations
  WHERE pharmacy_id IN (SELECT pharmacy_id FROM pharmacies WHERE is_prototype = TRUE);
  ```

---

## Summary of Findings by Severity

| Severity | Finding | Location |
|---|---|---|
| `CRITICAL` | None | — |
| `HIGH` | None | — |
| `MEDIUM` | Rollback SQL omits `DELETE FROM reservations` for prototype pharmacies (`ON DELETE RESTRICT`) | [IMPORT_INSTRUCTIONS.md](file:///C:/Users/ZIYAD/Desktop/MedFinder/docs/data-research/prototype-seed/IMPORT_INSTRUCTIONS.md) |
| `LOW` | Offline tests use mocked JDBC proxies rather than live PostgreSQL | [PrototypeSeedImporterTest.java](file:///C:/Users/ZIYAD/Desktop/MedFinder/src/test/java/com/medfinder/test/PrototypeSeedImporterTest.java) |
| `PASS` | Password hashing, `is_prototype` auth guard, idempotency, transaction rollback, migration, and CSV integrity | All inspected files |

**Final Recommendation:** **`APPROVED AFTER SPECIFIED FIXES`** — Add the `DELETE FROM reservations` step to `IMPORT_INSTRUCTIONS.md` Section 5, then proceed with applying `001_add_prototype_seed_support.sql` and running `PrototypeSeedImporter`.
