# MedFinder Stage M1 — PostgreSQL RPC Function Design

All 7 functions are defined inside Supabase PostgreSQL as `SECURITY DEFINER` with `SET search_path = pg_catalog, public, pg_temp`, invoked by the Supabase Edge Function using `service_role`.

> **Historical draft artifact:** [002_rpc_functions_DRAFT_NOT_EXECUTED.sql](file:///C:/Users/ZIYAD/Desktop/MedFinder/docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql) retains its original draft filename. The [M1 Step 7 production deployment report](./M1_STEP_7_PRODUCTION_DEPLOYMENT_REPORT.md) records that this exact, hash-matched script was subsequently executed successfully in production. The filename describes its original status, not the current deployment status. Do not execute this script again as part of this documentation correction.

---

## Security Rules Applied to All RPCs
1. **`SET search_path = pg_catalog, public, pg_temp`:** Places `pg_catalog` first to prevent built-in operator/function shadowing while keeping all application tables schema-qualified (`public.*`).
2. **Restricted Execution Privileges:** `REVOKE ALL ON FUNCTION ... FROM PUBLIC, anon, authenticated;` and `GRANT EXECUTE ... TO service_role;` for all registration and reservation-mutation RPCs. (Only read-only `rpc_search_nearby_medicines` may optionally grant `anon, authenticated` if desired, or remain `service_role`-only behind the Edge Function.)
3. **Trusted Caller Identity:** Protected RPCs (`rpc_create_reservation`, `rpc_approve_reservation`, `rpc_reject_reservation`, `rpc_cancel_reservation`) accept the verified `user_id` extracted by the Edge Function from MedFinder's HMAC-SHA256 Bearer token—never from untrusted mobile JSON payloads.
4. **Password Hashing:** `PasswordUtil` PBKDF2-HMAC-SHA256 (`120,000` iterations) hashing/verification happens in the Edge Function (`crypto.subtle`) so `rpc_register_customer` / `rpc_register_pharmacy` receive an already-hashed `p_password_hash` (`pbkdf2_sha256$120000$...`).

---

## 1. `rpc_register_customer`
- **Parameters:** `p_username TEXT`, `p_email TEXT`, `p_password_hash TEXT`, `p_phone_number TEXT`, `p_address TEXT`
- **Returns:** Table `(user_id INT, username VARCHAR, email VARCHAR, role VARCHAR, phone_number VARCHAR, address VARCHAR)`
- **Validation:** Non-blank inputs, `p_email` contains `@`, `p_password_hash` starts with `pbkdf2_sha256$`.
- **Transaction & Errors:** Single PL/pgSQL transaction inserts `users` (`role = 'CUSTOMER'`) and `customer_profiles`. Duplicate username/email raises `23505` -> Edge Function maps to HTTP `409 Conflict`.

## 2. `rpc_register_pharmacy`
- **Parameters:** `p_username TEXT`, `p_login_email TEXT`, `p_password_hash TEXT`, `p_pharmacy_name TEXT`, `p_address TEXT`, `p_phone_number TEXT`, `p_contact_email TEXT`, `p_opening_hours TEXT`
- **Returns:** Table `(user_id INT, username VARCHAR, email VARCHAR, role VARCHAR, pharmacy_id INT, pharmacy_name VARCHAR)`
- **Validation:** Non-blank inputs, valid `@` emails, `p_password_hash` prefix check.
- **Transaction & Errors:** Single transaction inserts `users` (`role = 'PHARMACY'`) and `pharmacies`. Duplicate username/login email raises `23505` -> HTTP `409 Conflict`.

## 3. `rpc_create_reservation`
- **Parameters:** `p_customer_id INT`, `p_pharmacy_id INT`, `p_items JSONB` (`[{"medicineId": 1, "quantity": 2}, ...]`)
- **Returns:** `JSONB` matching `ReservationResponse` (`reservationId`, `customerId`, `pharmacyId`, `status`, `createdAt`, `updatedAt`, `items`).
- **Validation & Authorization:** Edge Function verifies `CUSTOMER` role and supplies `p_customer_id` from token. Function verifies `customer_profiles` and `pharmacies` existence, validates every JSON array element (`medicineId > 0`, `quantity > 0`, integer bounds) before aggregating, and guards `SUM(quantity)` against PostgreSQL `INTEGER` overflow (`2147483647`).
- **Transaction & Errors:** Aggregates duplicate `medicineId` quantities (`SUM(quantity)`), verifies each item exists in `inventory` for `p_pharmacy_id` (raises `P0002` / `404` or `400` if missing), snapshots `inventory.price` into `reservation_items.unit_price`, and inserts `reservations` (`PENDING`) + `reservation_items` atomically.

## 4. `rpc_approve_reservation`
- **Parameters:** `p_reservation_id INT`, `p_owner_user_id INT`
- **Returns:** `JSONB` matching `ReservationResponse` (`status: "APPROVED"`).
- **Authorization:** Resolves `pharmacy_id` from `pharmacies WHERE user_id = p_owner_user_id`.
- **Transaction & Locking:**
  1. `SELECT status, pharmacy_id FROM reservations WHERE reservation_id = p_reservation_id FOR UPDATE;`
  2. Raises `P0002` (`404`) if missing, `42501` (`403`) if `pharmacy_id` mismatch, `P0001` (`409`) if `status <> 'PENDING'`.
  3. Iterates `reservation_items` **`ORDER BY medicine_id ASC`** and locks each `public.inventory` row individually with `SELECT ... FOR UPDATE` (avoiding PostgreSQL's `LEFT JOIN ... FOR UPDATE` restriction while preserving deadlock-safe lock ordering).
  4. Explicitly raises `P0001` (`409 Conflict`) if any inventory row is missing or `quantity_available < quantity`, rolling back the entire transaction.
  5. Deducts `quantity_available`, updates `reservations.status = 'APPROVED', updated_at = NOW()`, and returns updated reservation JSONB.

## 5. `rpc_reject_reservation`
- **Parameters:** `p_reservation_id INT`, `p_owner_user_id INT`
- **Returns:** `JSONB` matching `ReservationResponse` (`status: "REJECTED"`).
- **Transaction & Locking:** Resolves `pharmacy_id` from `p_owner_user_id`, locks `reservations ... FOR UPDATE`, verifies ownership (`403`) and `status = 'PENDING'` (`409`), updates to `'REJECTED'`.

## 6. `rpc_cancel_reservation`
- **Parameters:** `p_reservation_id INT`, `p_customer_id INT`
- **Returns:** `JSONB` matching `ReservationResponse` (`status: "CANCELLED"`).
- **Transaction & Locking:** Locks `reservations ... FOR UPDATE`, verifies `customer_id = p_customer_id` (`403` on mismatch) and `status = 'PENDING'` (`409`), updates to `'CANCELLED'`.

## 7. `rpc_search_nearby_medicines`
- **Parameters:** `p_medicine_name TEXT`, `p_latitude DOUBLE PRECISION`, `p_longitude DOUBLE PRECISION`, `p_radius_km DOUBLE PRECISION DEFAULT NULL`
- **Returns:** Table matching `MedicineSearchResultDto` (`medicine_id`, `medicine_name`, `description`, `category`, `manufacturer`, `pharmacy_id`, `pharmacy_name`, `pharmacy_address`, `pharmacy_phone`, `price`, `available_quantity`, `latitude`, `longitude`, `distance_km`, `is_prototype`, `is_estimated`).
- **Validation & Behavior:** Rejects `NULL`, `NaN`, `Infinity`, and out-of-range `p_latitude ∈ [-90, 90]`, `p_longitude ∈ [-180, 180]`, and `p_radius_km > 0`. Uses literal case-insensitive substring matching (`STRPOS(LOWER(m.medicine_name), LOWER(TRIM(p_medicine_name))) > 0`) instead of unescaped `LIKE`, excludes `quantity_available <= 0` and `NULL` coordinates, computes Haversine distance (`6371.0 * 2 * ATAN2(...)`), filters `p_radius_km`, and orders by `distance_km ASC, i.price ASC, p.pharmacy_name ASC`.
