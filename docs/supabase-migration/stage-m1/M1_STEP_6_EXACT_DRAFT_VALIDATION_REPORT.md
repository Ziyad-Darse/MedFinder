# MedFinder — Stage M1 Step 6: Exact-Draft PostgreSQL Validation Report

**Date:** 2026-12-22  
**Execution Target:** Disposable Local PostgreSQL 17.12 (`127.0.0.1:55432`, database `medfinder_step6`)  
**Live Supabase Changes:** **NONE** (No connection or SQL executed against live Supabase)

---

## 1. PostgreSQL Version & Test Environment

- **PostgreSQL Version:** `PostgreSQL 17.12` (`psql (PostgreSQL) 17.12`, `initdb (PostgreSQL) 17.12`)
- **Environment:** Isolated disposable local cluster initialized in temporary scratch storage, listening on `127.0.0.1:55432`, with Supabase-equivalent test roles (`anon`, `authenticated`, `service_role` with `BYPASSRLS`, `postgres` superuser/bypassrls, and `untrusted_user`).
- **Cleanup:** Disposable cluster stopped and temporary test directory removed after validation.

---

## 2. Backup Checksum Verification

- **File:** `docs/supabase-migration/stage-m1/backups/medfinder_pre_m1_20261221_212015Z.dump` (`70,758` bytes)
- **Expected SHA-256:** `4CB43F787D24F031C1E0323E03E224D0C505A89158B0089E7EFEA875B430F401`
- **Actual SHA-256:** `4CB43F787D24F031C1E0323E03E224D0C505A89158B0089E7EFEA875B430F401` (**MATCH**)
- **`pg_restore --list`:** Succeeded (exit code `0`, `94` TOC lines), containing all seven application tables and their `TABLE DATA` entries.
- **Backup Integrity:** Unmodified (post-test SHA-256 identical).

---

## 3. Restored Database Baseline

Restored from `medfinder_pre_m1_20261221_212015Z.dump` into `medfinder_step6`:

| Table | Restored Row Count | Notes |
| :--- | ---: | :--- |
| `users` | 172 | 170 prototype, 2 genuine |
| `customer_profiles` | 2 | Genuine customer profiles |
| `pharmacies` | 170 | All prototype |
| `medicines` | 40 | Reference catalog |
| `inventory` | 1,700 | All `is_estimated = TRUE` |
| `reservations` | 0 | — |
| `reservation_items` | 0 | — |

- **Genuine Customer Accounts ([REDACTED ACCOUNT IDS]):** Both verified present with `role = 'CUSTOMER'` and `is_prototype = false`.

---

## 4. Pre-Test SQL Draft Hashes

| File | Size (Bytes) | Pre-Test SHA-256 |
| :--- | ---: | :--- |
| `docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql` | 20,512 | `BE1A79EB6E65D852722C89E0B9012D51D857B3300337CF7B3D5DEACE10BE1D4E` |
| `docs/supabase-migration/stage-m1/003_rls_policies_DRAFT_NOT_EXECUTED.sql` | 2,332 | `10D56E0850F887F9438C85316CDAE64BC41E05042EE3E3BFB1492DAC812C001F` |

---

## 5. SQL Execution Results (`ON_ERROR_STOP=1`)

1. **`002_rpc_functions_DRAFT_NOT_EXECUTED.sql`:** **PASS** — Exit code `0`. Executed 7 `CREATE FUNCTION`, 7 `REVOKE`, and 7 `GRANT` statements with zero errors.
2. **`003_rls_policies_DRAFT_NOT_EXECUTED.sql`:** **PASS** — Exit code `0`. Executed 7 `ALTER TABLE ... ENABLE ROW LEVEL SECURITY`, 1 `REVOKE ALL ON TABLE ... FROM anon, authenticated`, and 7 `CREATE POLICY deny_all_*` statements with zero errors.

---

## 6. Critical Validation Test Results

| Test Case | Status | Verified Behavior |
| :--- | :---: | :--- |
| **7 RPC Functions, Signatures, `SECURITY DEFINER`, `search_path`** | PASS | All 7 `rpc_*` functions exist in `public` with exact expected signatures, `prosecdef = t`, and `search_path=pg_catalog, public, pg_temp`. |
| **Function Execution Privileges (`proacl`)** | PASS | All 7 functions restricted to `{postgres=X/postgres,service_role=X/postgres}`. |
| **Untrusted Role & `anon`/`authenticated` Block** | PASS | `untrusted_user`, `anon`, and `authenticated` all blocked (`42501`) from executing RPCs and accessing all 7 tables. |
| **RLS & Deny-All Policies** | PASS | `relrowsecurity = t` and `deny_all_*` policy (`FOR ALL TO anon, authenticated USING (false) WITH CHECK (false)`) present on all 7 tables. |
| **Java JDBC Role (`postgres`) Compatibility** | PASS | `postgres` (`rolbypassrls = t`) retained full direct access to `public.users` (`172` rows). |
| **Customer & Pharmacy Registration** | PASS | `rpc_register_customer` (`user_id = [REDACTED]`) and `rpc_register_pharmacy` (`pharmacy_id = [REDACTED]`) created matching rows with `is_prototype = FALSE`. |
| **Duplicate Username/Email (Case-Insensitive)** | PASS | `[REDACTED TEST USERNAME]` vs `[REDACTED TEST USERNAME]` username and email rejected with `23505`. |
| **Reservation Creation & Duplicate Medicine Merging** | PASS | Two items for the same `medicineId` (`2` + `3`) merged into a single `reservation_items` row (`quantity = 5`). |
| **Invalid Quantities, Overflow & Missing Inventory** | PASS | `0`, `-1`, `'2.5'`, duplicate sum `> 2147483647`, and unstocked medicine rejected with `22023` and zero partial inserts. |
| **Unit-Price Snapshot Preservation** | PASS | `reservation_items.unit_price` (`125.50`) preserved after `inventory.price` updated to `999.99`. |
| **Approval & Stock Deduction** | PASS | Sufficient stock (`5 <= 10`) transitioned reservation to `APPROVED` and decremented `quantity_available` to `5`. |
| **Insufficient Stock & Missing Inventory Rollback** | PASS | Multi-item approval (`2 <= 10` and `5 > 1`) rolled back with `P0001`, leaving `m1 = 10`, `m2 = 1`; missing inventory at approval raised `P0001`. |
| **Concurrent Approval Without Overselling** | PASS | Two parallel `service_role` approvals each requesting `3` units with `quantity_available = 4`: reservation A succeeded (`APPROVED`, `quantity_available = 1`), reservation B rolled back (`P0001: Insufficient stock for medicine ID [REDACTED ID].`) and remained `PENDING`. |
| **Cross-Customer & Cross-Pharmacy Authorization** | PASS | Customer B cancel and Pharmacy B approve/reject on Pharmacy A/Customer A reservations rejected with `42501`. |
| **Rejection, Cancellation & Terminal Status Enforcement** | PASS | `REJECTED` and `CANCELLED` transitions succeeded; subsequent approve/reject/cancel on `APPROVED`, `REJECTED`, or `CANCELLED` rejected with `P0001`. |
| **Nearby Medicine Search & Invalid Input Handling** | PASS | `Amoxicillin` (`8.99, 38.78, 10`) returned `64` in-stock results with non-null coordinates (`0.335`–`9.47` km). Invalid coords/radius (`91`, `'NaN'`, `181`, `0`, `-5`, `'Infinity'`) rejected with `22023`. `'_'` returned `0` rows; `'%'` matched `143` rows corresponding only to medicines literally containing `%`. |

---

## 7. Post-Test SQL Draft Hashes & Match Confirmation

| File | Post-Test SHA-256 | Matches Pre-Test? |
| :--- | :--- | :---: |
| `docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql` | `BE1A79EB6E65D852722C89E0B9012D51D857B3300337CF7B3D5DEACE10BE1D4E` | **YES (Identical)** |
| `docs/supabase-migration/stage-m1/003_rls_policies_DRAFT_NOT_EXECUTED.sql` | `10D56E0850F887F9438C85316CDAE64BC41E05042EE3E3BFB1492DAC812C001F` | **YES (Identical)** |

---

## 8. Failed, Skipped, or Unverified Tests

- **Failed:** None (`0`).
- **Skipped / Unverified in Local PostgreSQL Scope:** None within the PostgreSQL SQL/RPC/RLS scope. (Edge Function PBKDF2 / `is_prototype` login rejection and PostgREST HTTP `401`/`403` responses are application/HTTP-layer checks outside local PostgreSQL.)

---

## 9. Live Supabase Non-Modification Confirmation

Confirmed: Zero connections, queries, or modifications were performed against the live Supabase project during Step 6. Both draft SQL files remain unmodified and marked as drafts.

---

## 10. Final Verdict

**`EXACT DRAFTS VALIDATED — READY FOR PRODUCTION APPROVAL`**

Stopping here and awaiting explicit user approval before any production deployment.
