# MedFinder — Stage M1 Step 7: Controlled Production SQL Deployment Report

## 1. Deployment Date & Time (UTC)
- **Prerequisite Verification Start:** `2026-12-22T10:48:02Z`
- **Draft 002 Execution:** `2026-12-22T10:48:23Z`
- **Draft 003 Execution:** `2026-12-22T10:48:57Z`

## 2. Supabase PostgreSQL Version & Connected Role
- **PostgreSQL Version:** `PostgreSQL 17.12 on aarch64-unknown-linux-gnu, compiled by gcc (GCC) 15.2.0, 64-bit`
- **Connected Identity:** `current_user = postgres`, `session_user = postgres`, `current_database = postgres`
- **Role Attributes:** `postgres` (`rolsuper = f`, `rolbypassrls = t`), `service_role` (`rolsuper = f`, `rolbypassrls = t`), `anon` (`rolsuper = f`, `rolbypassrls = f`), `authenticated` (`rolsuper = f`, `rolbypassrls = f`).

## 3. Backup Checksum Verification
- **File:** `docs/supabase-migration/stage-m1/backups/medfinder_pre_m1_20261221_212015Z.dump`
- **Expected SHA-256:** `4CB43F787D24F031C1E0323E03E224D0C505A89158B0089E7EFEA875B430F401`
- **Actual SHA-256:** `4CB43F787D24F031C1E0323E03E224D0C505A89158B0089E7EFEA875B430F401` (**MATCH**)

## 4. Pre-Execution SQL Hashes
- **`docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql`**
  - SHA-256: `BE1A79EB6E65D852722C89E0B9012D51D857B3300337CF7B3D5DEACE10BE1D4E` (**MATCH**)
- **`docs/supabase-migration/stage-m1/003_rls_policies_DRAFT_NOT_EXECUTED.sql`**
  - SHA-256: `10D56E0850F887F9438C85316CDAE64BC41E05042EE3E3BFB1492DAC812C001F` (**MATCH**)

## 5. SQL 002 Execution Result
- **Script:** `002_rpc_functions_DRAFT_NOT_EXECUTED.sql` (`ON_ERROR_STOP=1`)
- **Result:** **SUCCESS** — `7 CREATE FUNCTION`, `7 REVOKE`, `7 GRANT` statements executed with zero errors.

## 6. SQL 002 Post-Execution Verification
All seven RPC functions exist in `public` with exact validated signatures, `SECURITY DEFINER` (`prosecdef = t`), hardened `search_path=pg_catalog, public, pg_temp`, and `proacl = {postgres=X/postgres,service_role=X/postgres}`:

| Function | `SECURITY DEFINER` | `PUBLIC` Exec | `anon` Exec | `authenticated` Exec | `service_role` Exec |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `rpc_register_customer` | `t` | `f` | `f` | `f` | `t` |
| `rpc_register_pharmacy` | `t` | `f` | `f` | `f` | `t` |
| `rpc_create_reservation` | `t` | `f` | `f` | `f` | `t` |
| `rpc_approve_reservation` | `t` | `f` | `f` | `f` | `t` |
| `rpc_reject_reservation` | `t` | `f` | `f` | `f` | `t` |
| `rpc_cancel_reservation` | `t` | `f` | `f` | `f` | `t` |
| `rpc_search_nearby_medicines` | `t` | `f` | `f` | `f` | `t` |

## 7. SQL 003 Execution Result
- **Script:** `003_rls_policies_DRAFT_NOT_EXECUTED.sql` (`ON_ERROR_STOP=1`)
- **Result:** **SUCCESS** — `7 ALTER TABLE ... ENABLE ROW LEVEL SECURITY`, `1 REVOKE ALL ON TABLE ... FROM anon, authenticated`, and `7 CREATE POLICY deny_all_*` statements executed with zero errors.

## 8. SQL 003 Post-Execution Verification
- **RLS Enabled:** `relrowsecurity = t` (`relforcerowsecurity = f`) on all 7 tables (`users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, `reservation_items`).
- **Policies Created:** `deny_all_users`, `deny_all_customer_profiles`, `deny_all_pharmacies`, `deny_all_medicines`, `deny_all_inventory`, `deny_all_reservations`, `deny_all_reservation_items` (`FOR ALL TO {anon,authenticated} USING (false) WITH CHECK (false)`).
- **Object Count Check:** `public_table_count = 7`, `public_rpc_count = 7`, `public_trigger_count = 0` (no unexpected objects created).

## 9. RLS & Effective Privilege Verification
Verified via `has_table_privilege` across all 7 tables:
- `anon`: `SELECT = f`, `INSERT = f`, `UPDATE = f`, `DELETE = f` on all 7 tables.
- `authenticated`: `SELECT = f`, `INSERT = f`, `UPDATE = f`, `DELETE = f` on all 7 tables.
- `service_role`: `SELECT = t`, `INSERT = t`, `UPDATE = t`, `DELETE = t` on all 7 tables, `rolbypassrls = t`, and `EXECUTE = t` on all 7 RPCs.
- `postgres`: `SELECT = t`, `INSERT = t`, `UPDATE = t`, `DELETE = t` on all 7 tables, and `rolbypassrls = t`.

## 10. Production Data Preservation Results

| Table | Total Rows | Prototype / Estimated | Genuine / Non-Estimated |
| :--- | ---: | ---: | ---: |
| `users` | 172 | 170 (`is_prototype = TRUE`) | 2 (`is_prototype = FALSE`) |
| `customer_profiles` | 2 | — | 2 |
| `pharmacies` | 170 | 170 (`is_prototype = TRUE`) | 0 (`is_prototype = FALSE`) |
| `medicines` | 40 | — | — |
| `inventory` | 1,700 | 1,700 (`is_estimated = TRUE`) | 0 (`is_estimated = FALSE`) |
| `reservations` | 0 | — | — |
| `reservation_items` | 0 | — | — |

- **Genuine Accounts (individual IDs redacted):** Both verified present with `role = CUSTOMER`, `is_prototype = false`, and `has_profile = true` (no PII printed).

## 11. Java JDBC Compatibility Verification
- `postgres` retains `rolbypassrls = true` and `SELECT`/`INSERT`/`UPDATE`/`DELETE` privileges on all 7 tables, ensuring uninterrupted Java JDBC backend operation.

## 12. Warnings or Unexpected Behavior
- Initial `002` verification query used uppercase `'PUBLIC'` in `has_function_privilege('PUBLIC', ...)`, which PostgreSQL rejected (`ERROR: role "PUBLIC" does not exist`); re-running the read-only verification with lowercase `'public'` succeeded and confirmed `public_exec = f` on all 7 functions. No SQL deployment errors or unexpected database behavior occurred.

## 13. Exact Final Production State
- Live Supabase PostgreSQL 17.12 database now has:
  - All 7 hardened `SECURITY DEFINER` RPC functions in `public`, executable only by `postgres` and `service_role`.
  - RLS enabled on all 7 application tables with explicit `deny_all_*` policies and all `anon`/`authenticated` table privileges revoked.
  - All baseline data (`170/40/1,700` prototype records and genuine customer accounts [REDACTED ACCOUNT IDS]) completely preserved.
  - No Edge Functions deployed, no mobile API URL changes, and no Render service changes.

---

**Final Verdict:** **`M1 PRODUCTION SQL DEPLOYMENT SUCCESSFUL`**
