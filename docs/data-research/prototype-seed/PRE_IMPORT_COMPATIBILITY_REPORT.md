# MedFinder — Prototype Seed Data: Pre-Import Compatibility Report

**Audit Scope:** `docs/data-research/prototype-seed/` vs. [schema.sql](../../database-design/schema.sql) and Java Repositories (`src/com/medfinder/repository/`)  
**Mode:** Read-only compatibility audit (no schema, code, CSV, or database changes made)

---

## 1. Dataset Inspection Results

Programmatic inspection of `pharmacies_prototype.csv`, `medicines_prototype.csv`, `inventory_prototype.csv`, and `PROTOTYPE_SEED_README.md`:

| File | Rows | Columns | Missing Values | Duplicates | Length / Constraint Findings |
|---|---:|---:|---|---|---|
| `pharmacies_prototype.csv` | **170** | 17 | `0` empty in required fields (`pharmacy_id`, `pharmacy_name`, `address`, `phone_number`, `email`, `opening_hours`, `latitude`, `longitude`) | `0` duplicate `pharmacy_id`; `b2b@gishenpharmacy.org` shared across 3 Gishen branches (`2` duplicate `email` values) | **`official:lima-pharmacy` `phone_number` is `35` chars** (`+251 968 583 605 / +251 911 878 381`), exceeding `pharmacies.phone_number VARCHAR(30)` in `schema.sql`! |
| `medicines_prototype.csv` | **40** | 8 | `0` empty in `medicine_code`, `medicine_name`, `category`, `manufacturer`, `description` | `0` duplicate `medicine_code`; `0` duplicate `medicine_name` | All lengths within `schema.sql` limits (`medicine_name` max `73 <= 150`, `category` max `13 <= 100`, `manufacturer` max `25 <= 150`). |
| `inventory_prototype.csv` | **1,700** | 8 | `0` empty values; `0` negative prices; `0` negative quantities | `0` duplicate `(pharmacy_id, medicine_code)` pairs | **100% FK integrity**: `0` orphan `pharmacy_id`, `0` orphan `medicine_code`; `100%` tagged `data_origin=PROTOTYPE_ESTIMATE`. |

---

## 2. Existing Database Schema Assessment (`schema.sql`)

- **`users`**: `user_id` (`IDENTITY PK`), `username` (`VARCHAR(100) NOT NULL`, unique case-insensitive `uq_users_username_lower`), `email` (`VARCHAR(255) NOT NULL`, unique case-insensitive `uq_users_email_lower`), `password_hash` (`VARCHAR(255) NOT NULL`), `role` (`CHECK (role IN ('CUSTOMER', 'PHARMACY'))`), `uq_users_id_role` (`UNIQUE (user_id, role)`).
- **`pharmacies`**: `pharmacy_id` (`IDENTITY PK`), `user_id` (`INTEGER NOT NULL UNIQUE`), `role` (`DEFAULT 'PHARMACY' CHECK (role = 'PHARMACY')`), `pharmacy_name` (`VARCHAR(150) NOT NULL`), `address` (`VARCHAR(255) NOT NULL`), `phone_number` (`VARCHAR(30) NOT NULL`), `email` (`VARCHAR(255) NOT NULL`), `opening_hours` (`VARCHAR(100) NOT NULL`), composite FK `(user_id, role)` -> `users(user_id, role) ON DELETE CASCADE`.
  - **Missing columns:** No `latitude`, `longitude`, `external_id`, or `is_prototype` columns.
- **`medicines`**: `medicine_id` (`IDENTITY PK`), `medicine_name` (`VARCHAR(150) NOT NULL`), `description` (`TEXT NOT NULL DEFAULT ''`), `category` (`VARCHAR(100) NOT NULL DEFAULT ''`), `manufacturer` (`VARCHAR(150) NOT NULL DEFAULT ''`). No `external_code` column (cannot deduplicate idempotently without matching on `LOWER(medicine_name)` or adding `external_code`).
- **`inventory`**: `inventory_id` (`IDENTITY PK`), `pharmacy_id` (`FK -> pharmacies`), `medicine_id` (`FK -> medicines`), `price` (`NUMERIC(10,2) >= 0`), `quantity_available` (`INTEGER >= 0`), `updated_at` (`TIMESTAMPTZ DEFAULT NOW()`), `UNIQUE (pharmacy_id, medicine_id)`.
  - **Missing columns:** No `is_estimated` or `generated_at` / `data_origin` columns.
- **Java Repository Compatibility:** Inspection of `src/com/medfinder/repository/*.java` confirms **zero `SELECT *` queries**; all `INSERT` and `SELECT` statements use explicit column names. Adding nullable/defaulted columns to `pharmacies`, `medicines`, or `inventory` will **not** break existing Java repositories or REST endpoints.

---

## 3. CSV-to-Database Field Mapping

### `pharmacies_prototype.csv` -> `pharmacies` (+ `users`)
| CSV Column | Target Table.Column | Transformation / Rule |
|---|---|---|
| `pharmacy_id` | `pharmacies.external_id` *(proposed)* | Stable key (e.g., `osm:node/774899819`) for idempotent upsert |
| `pharmacy_name` (+ `branch_name`) | `pharmacies.pharmacy_name` | Append `branch_name` if helpful to distinguish branches; max `43` chars well within `150` |
| `address` | `pharmacies.address` | Direct (`max 98 <= 255`) |
| `phone_number` | `pharmacies.phone_number` | **Normalize `official:lima-pharmacy`** to primary `+251968583605` (or widen column) to fit `VARCHAR(30)` |
| `email` | `pharmacies.email` | Public contact email (distinct from `users.email`) |
| `opening_hours` | `pharmacies.opening_hours` | Direct (`max 33 <= 100`) |
| `latitude`, `longitude` | `pharmacies.latitude`, `pharmacies.longitude` *(proposed)* | `DOUBLE PRECISION` (nullable for manually registered pharmacies) |
| *(derived)* | `pharmacies.is_prototype` *(proposed)* | `TRUE` for seeded rows (`DEFAULT FALSE` for normal registrations) |

### `medicines_prototype.csv` -> `medicines`
| CSV Column | Target Table.Column | Rule |
|---|---|---|
| `medicine_code` | `medicines.external_code` *(proposed)* | Stable EFDA EML code (e.g., `EFDA-01-001`) for idempotent lookup |
| `medicine_name` | `medicines.medicine_name` | Direct (`max 73 <= 150`) |
| `description` | `medicines.description` | Direct (`max 107`) |
| `category` | `medicines.category` | Direct (`Painkiller`, `Antibiotic`, `Vitamin`, `Antihistamine`, `Other`) |
| `manufacturer` | `medicines.manufacturer` | Direct (`max 25 <= 150`) |

### `inventory_prototype.csv` -> `inventory`
| CSV Column | Target Table.Column | Rule |
|---|---|---|
| `pharmacy_id` | `inventory.pharmacy_id` | Resolve via `pharmacies.external_id` |
| `medicine_code` | `inventory.medicine_id` | Resolve via `medicines.external_code` (or `LOWER(medicine_name)`) |
| `price_etb` | `inventory.price` | Cast to `NUMERIC(10, 2)` |
| `quantity_available` | `inventory.quantity_available` | Cast to `INTEGER` |
| `data_origin` | `inventory.is_estimated` *(proposed)* | `TRUE` (`DEFAULT FALSE` for real pharmacy entries) |
| *(import timestamp)* | `inventory.generated_at` *(proposed)* | `TIMESTAMPTZ` recording when prototype inventory was generated |

---

## 4. Minimum Required Schema Changes (Additive Only)

```sql
-- 1. Support GPS coordinates, stable external IDs, and prototype identification on pharmacies
ALTER TABLE pharmacies
    ADD COLUMN IF NOT EXISTS latitude     DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS longitude    DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS external_id  VARCHAR(100) UNIQUE,
    ADD COLUMN IF NOT EXISTS is_prototype BOOLEAN NOT NULL DEFAULT FALSE;

-- 2. Support stable EFDA/reference code on medicines for idempotent seeding
ALTER TABLE medicines
    ADD COLUMN IF NOT EXISTS external_code VARCHAR(100) UNIQUE;

-- 3. Track estimated prototype inventory and generation date
ALTER TABLE inventory
    ADD COLUMN IF NOT EXISTS is_estimated BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS generated_at TIMESTAMPTZ;
```
*(All new columns are nullable or have safe defaults, preserving 100% compatibility with existing `PharmacyRepository`, `MedicineRepository`, and `InventoryRepository`.)*

---

## 5. Pharmacy Account Strategy (`users` Foreign Key)

Because `pharmacies.user_id` is `NOT NULL UNIQUE` referencing `users(user_id, role)` with `role = 'PHARMACY'`:
1. **Unique synthetic login identity:** Generate `username = 'proto_' || <sanitized_id>` (guaranteed unique and `<= 100` chars) and `email = 'proto.' || <sanitized_id> || '@medfinder-prototype.invalid'` (avoids `uq_users_email_lower` collision on shared `b2b@gishenpharmacy.org` and prevents real email delivery).
2. **Non-loginable random password hash:** Generate a unique cryptographically random 32-byte string per account at import time and hash it with `PasswordUtil.hashPassword(...)` (or a locked unhashable marker like `'!LOCKED_PROTOTYPE_ACCOUNT!'` that `PasswordUtil.verifyPassword` rejects). Never use a shared default password.
3. **Strict separation:** Because `is_prototype = TRUE` on `pharmacies` and the `users` accounts cannot log in with a shared password, real registered pharmacies and existing test accounts remain completely isolated.

---

## 6. Safe, Idempotent Import Strategy

1. **Pre-flight check:** Abort if `official:lima-pharmacy` `phone_number` exceeds `30` chars unless normalized to `+251968583605` in the importer.
2. **Single JDBC transaction (`conn.setAutoCommit(false)`):** Roll back the entire import on any SQL or validation error.
3. **Idempotent upserts keyed by `external_id` / `external_code`:**
   - Only insert `users` + `pharmacies` if `pharmacies.external_id` does not already exist (never overwrite existing `is_prototype = FALSE` real pharmacies).
   - Only insert `medicines` if `medicines.external_code` (and `LOWER(medicine_name)`) does not exist.
   - Insert `inventory` with `ON CONFLICT (pharmacy_id, medicine_id) DO NOTHING` so real pharmacy prices/stock are never overwritten.
4. **Clean rollback/removal:** Because prototype rows are tagged `is_prototype = TRUE` / `is_estimated = TRUE`, all prototype data can be cleanly deleted later without touching real user or customer data.

---

## 7. Risks & Unresolved Questions

1. **Blocking length error if unpatched:** `official:lima-pharmacy` has a 35-char `phone_number` (`+251 968 583 605 / +251 911 878 381`) vs. `VARCHAR(30)` in `schema.sql`. Importer must normalize it to `+251968583605`.
2. **Duplicate public email:** 3 Gishen branches share `b2b@gishenpharmacy.org`; handled by keeping `pharmacies.email` non-unique and generating unique `users.email` per branch.
3. **Scale of UI results:** Importing 1,700 inventory rows across 170 pharmacies will return many results per medicine search (e.g., ~42 pharmacies per EFDA medicine). Confirm whether you want all 170 pharmacies imported or a curated 25–30 pharmacy subset across sub-cities for faster mobile scrolling.
4. **Mobile/API coordinate display:** Existing `MedicineSearchResult` and `MedicineSearchResultDto` do not yet expose `latitude`/`longitude`—adding them to `schema.sql` prepares the DB, while exposing distance/directions in Java/React Native is a separate future step.

---

## 8. Recommended Implementation Sequence

1. **Approve & apply additive SQL migration** (`docs/database-design/migrations/001_add_pharmacy_coords_and_prototype_flags.sql`) adding `latitude`, `longitude`, `external_id`, `is_prototype` to `pharmacies`; `external_code` to `medicines`; and `is_estimated`, `generated_at` to `inventory`.
2. **Write a standalone Java importer** (`com.medfinder.tool.PrototypeSeedImporter`) that normalizes `official:lima-pharmacy` phone to `<= 30` chars, generates locked/random `PHARMACY` user hashes, and runs in one JDBC transaction with `ON CONFLICT DO NOTHING`.
3. **Run the importer** and verify row counts (`170` prototype pharmacies, `40` medicines, `1,700` inventory rows) + confirm existing `.\mvnw.cmd test` (`34/34`) still passes.
4. *(Optional next stage)* Expose `latitude`/`longitude` in `InventoryRepository` -> `MedicineSearchResult` -> `SearchController` -> mobile distance/directions UI.
