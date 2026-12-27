# MedFinder Stage M1 — Live Supabase Database Audit

**Supabase Project Reference:** `tdiynosmwyymepalvvdn`  
**Inspection Mode:** Read-only (`conn.setReadOnly(true)`)  
**Status:** Preparation only — **no schema, RLS, or data modifications were executed.**

---

## 1. Current JDBC Role & Privileges

| Attribute | Observed Live Value |
|---|---|
| `current_user` | `postgres` |
| `rolsuper` | `false` |
| `rolbypassrls` | `true` |

**Key Finding:** Because `postgres` has `rolbypassrls = true`, enabling Row Level Security (RLS) on the seven `public` tables will **not** block the existing Java JDBC backend (`ApiServer`) while both backends coexist during migration.

---

## 2. Actual vs. Documented Schema (`schema.sql` + Migration `001`)

All **7** documented tables exist in `public` and match `docs/database-design/schema.sql` plus `docs/database-design/migrations/001_add_prototype_seed_support.sql`:

| Table | Live Columns Verified | Key Constraints & Indexes Verified |
|---|---|---|
| `users` | `user_id`, `username`, `email`, `password_hash`, `role`, `created_at`, `is_prototype` | PK `users_pkey`, `uq_users_id_role`, `uq_users_username_lower`, `uq_users_email_lower`, role `CHECK (role IN ('CUSTOMER','PHARMACY'))` |
| `customer_profiles` | `user_id`, `role`, `phone_number`, `address` | PK `customer_profiles_pkey`, `CHECK (role = 'CUSTOMER')`, composite FK `fk_customer_profiles_user_role` (`ON DELETE CASCADE`) |
| `pharmacies` | `pharmacy_id`, `user_id`, `role`, `pharmacy_name`, `address`, `phone_number`, `email`, `opening_hours`, `latitude`, `longitude`, `secondary_phone`, `source_url`, `external_id`, `is_prototype` | PK `pharmacies_pkey`, `pharmacies_user_id_key`, `uq_pharmacies_external_id`, `CHECK (role = 'PHARMACY')`, composite FK `fk_pharmacies_user_role` (`ON DELETE CASCADE`), `chk_pharmacies_latitude_range`, `chk_pharmacies_longitude_range`, `idx_pharmacies_coords` (partial), `idx_pharmacies_is_prototype` |
| `medicines` | `medicine_id`, `medicine_name`, `description`, `category`, `manufacturer`, `external_code`, `is_prototype` | PK `medicines_pkey`, `uq_medicines_external_code`, `idx_medicines_name_lower`, `idx_medicines_category_lower` |
| `inventory` | `inventory_id`, `pharmacy_id`, `medicine_id`, `price`, `quantity_available`, `updated_at`, `is_estimated`, `generated_at` | PK `inventory_pkey`, `uq_inventory_pharmacy_medicine`, `price >= 0`, `quantity_available >= 0`, FK to `pharmacies` (`ON DELETE CASCADE`) and `medicines` (`ON DELETE RESTRICT`), partial `idx_inventory_medicine_price`, `idx_inventory_is_estimated` |
| `reservations` | `reservation_id`, `customer_id`, `pharmacy_id`, `status`, `created_at`, `updated_at` | PK `reservations_pkey`, `status IN ('PENDING','APPROVED','REJECTED','CANCELLED')`, FKs to `customer_profiles` and `pharmacies` (`ON DELETE RESTRICT`), `idx_reservations_customer_id`, `idx_reservations_pharmacy_status` |
| `reservation_items` | `item_id`, `reservation_id`, `medicine_id`, `quantity`, `unit_price` | PK `reservation_items_pkey`, `uq_reservation_items_res_med`, `quantity > 0`, `unit_price >= 0`, FKs to `reservations` (`ON DELETE CASCADE`) and `medicines` (`ON DELETE RESTRICT`) |

**Functions & Triggers Observed in `public`:**
- `(no functions)` in `public`
- `(no triggers)` in `public` *(Role integrity is enforced by composite foreign keys `fk_customer_profiles_user_role` and `fk_pharmacies_user_role` rather than triggers.)*

---

## 3. Existing RLS Status & Role Grants (CRITICAL FINDING)

- **RLS Status (`pg_tables.rowsecurity`):** **`false` on all 7 tables**.
- **Policies (`pg_policies`):** **`(none)`**.
- **Table Grants (`information_schema.role_table_grants`):**
  - `anon`, `authenticated`, `service_role`, and `postgres` all currently hold `SELECT, INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER` on all 7 tables.

**Risk at audit time:** Because RLS was disabled and `anon` had full table privileges, a party holding the Supabase project URL and public `anon` key could query or mutate tables directly via PostgREST. The later [M1 Step 7 production deployment report](./M1_STEP_7_PRODUCTION_DEPLOYMENT_REPORT.md) records RLS enabled with deny-all policies and `anon`/`authenticated` table privileges revoked. This document correction does not repeat the production verification.

---

## 4. Historical M1 Data Snapshot

The following counts are preserved as recorded by this earlier read-only audit; they are not a new or current live verification:
- Genuine users (`is_prototype = FALSE`): `1`
- Prototype users (`is_prototype = TRUE`): `170`
- Prototype pharmacies (`is_prototype = TRUE`): `170` (`0` missing coordinates)
- Prototype medicines (`is_prototype = TRUE`): `40`
- Estimated inventory (`is_estimated = TRUE`): `1,700`
- Reservations / reservation items: `0` / `0`

Later evidence in the [M1 Step 7 production deployment report](./M1_STEP_7_PRODUCTION_DEPLOYMENT_REPORT.md) and [M2 Step 7B workflow report](../stage-m2/M2_STEP_7B_COMPLETE_PHYSICAL_WORKFLOW_REPORT.md) documents this latest baseline:

| Table | Documented Count |
|---|---:|
| `users` | 172 |
| `customer_profiles` | 2 |
| `pharmacies` | 170 |
| `medicines` | 40 |
| `inventory` | 1,700 |
| `reservations` | 0 |
| `reservation_items` | 0 |

These later report counts supersede the earlier snapshot as the latest documented baseline. This documentation reconciliation does not query or newly verify the live production database.
