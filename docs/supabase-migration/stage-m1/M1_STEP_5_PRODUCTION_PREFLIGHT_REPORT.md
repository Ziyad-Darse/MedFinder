# MedFinder — Stage M1 Step 5: Read-Only Live Production Preflight Report

**Date:** 2026-12-22
**Mode:** Read-Only Inspection (`SET default_transaction_read_only = on`)
**Target:** Live Supabase PostgreSQL 17.12 (`aarch64-unknown-linux-gnu`)
**Execution Against Production:** **NONE** (No DDL, DML, DCL, or draft SQL executed)

---

## 1. Live Connection & Role Verification

- **PostgreSQL Version:** `PostgreSQL 17.12 on aarch64-unknown-linux-gnu, compiled by gcc (GCC) 15.2.0, 64-bit`
- **Connected Identity:** `current_user = postgres`, `session_user = postgres`, `current_database = postgres`
- **Role Attributes:**

| Role | `rolsuper` | `rolbypassrls` | `rolinherit` | `rolcreaterole` | `rolcreatedb` | `rolcanlogin` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `postgres` (Java JDBC role) | `false` | `true` | `true` | `true` | `true` | `true` |
| `service_role` | `false` | `true` | `true` | `false` | `false` | `false` |
| `authenticated` | `false` | `false` | `true` | `false` | `false` | `false` |
| `anon` | `false` | `false` | `true` | `false` | `false` | `false` |

- **Role Memberships (`postgres`):** `anon`, `authenticated`, `authenticator`, `pg_create_subscription`, `pg_monitor`, `pg_read_all_data`, `pg_signal_backend`, `service_role`, `supabase_privileged_role`.
- **Java JDBC Compatibility:** `postgres` is not a superuser (`rolsuper = false`), but it has `rolbypassrls = true` and full direct privileges on all seven application tables. Enabling RLS and revoking `anon`/`authenticated` table privileges in `003_rls_policies_DRAFT_NOT_EXECUTED.sql` will not block the Java JDBC backend.

---

## 2. Live Row-Count Baseline

| Table | Total Rows | Prototype / Estimated | Genuine / Non-Estimated |
| :--- | ---: | ---: | ---: |
| `users` | 172 | 170 (`is_prototype = TRUE`) | 2 (`is_prototype = FALSE`) |
| `customer_profiles` | 2 | — | 2 |
| `pharmacies` | 170 | 170 (`is_prototype = TRUE`) | 0 (`is_prototype = FALSE`) |
| `medicines` | 40 | — | — |
| `inventory` | 1,700 | 1,700 (`is_estimated = TRUE`) | 0 (`is_estimated = FALSE`) |
| `reservations` | 0 | — | — |
| `reservation_items` | 0 | — | — |

---

## 3. Genuine Account Preservation Check

| Account record | `role` | `is_prototype` | `has_customer_profile` |
| :--- | :--- | :---: | :---: |
| Genuine CUSTOMER account (ID redacted) | `CUSTOMER` | `false` | `true` |
| Genuine CUSTOMER account (ID redacted) | `CUSTOMER` | `false` | `true` |

Both genuine customer accounts remain intact, non-prototype, and linked to `customer_profiles`. Individual account identifiers are redacted. (No PII, names, emails, hashes, or tokens were printed.)

---

## 4. RLS & Table Privilege Status

- **Current RLS Status:** `rls_enabled = false` and `force_rls = false` on all seven tables (`users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, `reservation_items`).
- **Existing `pg_policies` (`public`):** `0` policies.
- **Schema `public` Privileges:** `postgres` has `USAGE` and `CREATE`; `anon`, `authenticated`, and `service_role` have `USAGE`.
- **Table Privileges:** Currently, `postgres`, `service_role`, `anon`, and `authenticated` all hold `SELECT`, `INSERT`, `UPDATE`, and `DELETE` privileges on all seven application tables. Because RLS is currently disabled, `anon` and `authenticated` currently have direct table access until `003_rls_policies_DRAFT_NOT_EXECUTED.sql` is applied.

---

## 5. Existing RPC Function Check

Inspected `pg_proc` for `rpc_register_customer`, `rpc_register_pharmacy`, `rpc_create_reservation`, `rpc_approve_reservation`, `rpc_reject_reservation`, `rpc_cancel_reservation`, `rpc_search_nearby_medicines`, and any `public.rpc_%` functions:

- **Result:** `0` functions found. No conflicting or unexpected `rpc_*` functions exist in the live database.

---

## 6. Backup Checksum & Restore-List Verification

- **File:** `docs/supabase-migration/stage-m1/backups/medfinder_pre_m1_20261221_212015Z.dump` (`70,758` bytes)
- **Expected SHA-256:** `4CB43F787D24F031C1E0323E03E224D0C505A89158B0089E7EFEA875B430F401`
- **Actual SHA-256:** `4CB43F787D24F031C1E0323E03E224D0C505A89158B0089E7EFEA875B430F401` (**MATCH**)
- **`pg_restore --list`:** Succeeded (exit code `0`, `94` TOC entries). Verified presence of both `TABLE public ...` definitions and `TABLE DATA public ...` entries for all seven tables: `users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, and `reservation_items`.

---

## 7. SQL Draft Identity & Hash Verification

- **`docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql`**
  - Size: `20,512` bytes
  - Current SHA-256: `BE1A79EB6E65D852722C89E0B9012D51D857B3300337CF7B3D5DEACE10BE1D4E`
  - Draft Label: Confirmed (`DRAFT ONLY — NOT EXECUTED IN PRODUCTION (Stage M1 Preparation)`).
- **`docs/supabase-migration/stage-m1/003_rls_policies_DRAFT_NOT_EXECUTED.sql`**
  - Size: `2,332` bytes
  - Current SHA-256: `10D56E0850F887F9438C85316CDAE64BC41E05042EE3E3BFB1492DAC812C001F`
  - Draft Label: Confirmed (`DRAFT ONLY — NOT EXECUTED IN PRODUCTION (Stage M1 Preparation)`).
- **Hash Comparison Limitation:** SHA-256 hashes of these two draft files were not recorded during Step 4. Consequently, byte-for-byte identity with the Step 4 tested files cannot be cryptographically asserted from Step 4 logs alone. It is recommended to rerun the disposable local PostgreSQL 17.12 validation against these exact hashed files prior to production execution if strict hash-attested validation is required.

---

## 8. Discrepancies & Risks

1. **Unprotected Live Tables Until M1 Execution:** `anon` and `authenticated` currently have `SELECT`/`INSERT`/`UPDATE`/`DELETE` privileges on all seven tables with RLS disabled (`rls_enabled = false`). Applying `002` and `003` resolves this.
2. **Draft Hash Attestation Gap:** Step 4 did not record file hashes for `002` and `003` (mitigated by recording current hashes above and rerunning disposable validation if desired before execution).
3. **Post-Deployment Verification Still Needed:** After controlled execution, Java `.\mvnw.cmd test` and PostgREST `anon` endpoint checks (`401`/`403`) should be run to confirm end-to-end production behavior.

---

## 9. Final Verdict

**`READY FOR CONTROLLED PRODUCTION DEPLOYMENT`**

No SQL drafts were executed against live Supabase during this preflight. Awaiting explicit approval before proceeding with controlled production execution.
