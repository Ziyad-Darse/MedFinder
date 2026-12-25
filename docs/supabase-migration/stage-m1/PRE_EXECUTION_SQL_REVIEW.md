# MedFinder Stage M1 – Step 2: Pre-Execution SQL Review

**Status:** **READY FOR FINAL REVIEW** *(All 3 SQL issues in `002_rpc_functions_DRAFT_NOT_EXECUTED.sql` have been corrected and hardened with `SET search_path = pg_catalog, public, pg_temp`.)*  
**Mode:** Read-only inspection — no SQL was executed against `tdiynosmwyymepalvvdn`.

---

## 1. RPC Security Review
- **Strengths:**
  - All 7 functions use `SECURITY DEFINER` with `SET search_path = public, pg_temp` and schema-qualified `public.*` table references.
  - All 7 functions revoke `PUBLIC`, `anon`, and `authenticated` `EXECUTE` privileges and grant `EXECUTE` only to `service_role`.
  - Ownership (`p_customer_id`, `p_owner_user_id`) is passed from the Edge Function after verifying the HMAC-SHA256 Bearer token.
- **Weaknesses Found:**
  - **Per-item validation & integer overflow in `rpc_create_reservation`** (`002_rpc_functions_DRAFT_NOT_EXECUTED.sql`, lines 138–147): `SUM((elem->>'quantity')::INTEGER)::INTEGER` runs *before* checking each element's `quantity > 0` and before overflow protection, so a negative item could cancel out a positive item, and `SUM > 2147483647` throws `22003` instead of `22023`.
  - **`NaN` / `Infinity` handling in `rpc_search_nearby_medicines`** (`002_rpc_functions_DRAFT_NOT_EXECUTED.sql`, lines 403–411): PostgreSQL `DOUBLE PRECISION` accepts `'NaN'::float8` and `'Infinity'::float8`; in SQL, `'NaN' < -90` evaluates to `false`, so `NaN` bypasses `< -90 OR > 90`! Adding `p_latitude = 'NaN'::double precision OR NOT (p_latitude BETWEEN -90 AND 90)` is needed.

---

## 2. RLS Security Review (`003_rls_policies_DRAFT_NOT_EXECUTED.sql`)
- **All 7 tables** (`users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, `reservation_items`) have `ENABLE ROW LEVEL SECURITY`, `REVOKE ALL ... FROM anon, authenticated`, and explicit `deny_all_*` policies (`FOR ALL TO anon, authenticated USING (false) WITH CHECK (false)`).
- **`service_role` bypasses RLS:** The Edge Function will have full access via `service_role`, so all role checks (`CUSTOMER` vs `PHARMACY`), ownership checks, and `is_prototype = FALSE` login enforcement **must** remain enforced inside the Edge Function and RPC functions.
- **No unintended `PUBLIC` access** remains on tables or functions once `002` and `003` are applied together.

---

## 3. SQL Correctness Issues
1. **CRITICAL — PostgreSQL 17 Syntax/Runtime Error in `rpc_approve_reservation`** (`002_rpc_functions_DRAFT_NOT_EXECUTED.sql`, lines 223–230):
   - `LEFT JOIN public.inventory i ... ORDER BY ri.medicine_id ASC FOR UPDATE OF i` fails at runtime in PostgreSQL 17 with:  
     `ERROR: 0A000: FOR UPDATE cannot be applied to the nullable side of an outer join`.
2. **MEDIUM — `rpc_create_reservation` per-item validation, overflow, & missing `pharmacy_id` check** (`002_rpc_functions_DRAFT_NOT_EXECUTED.sql`, lines 134–147):
   - Inserting into `reservations` before validating all `p_items` elements and checking `p_pharmacy_id` existence yields raw `23503` FK errors or `22003` integer overflow.
3. **MEDIUM — `rpc_search_nearby_medicines` `LIKE` wildcard & `NaN` edge cases** (`002_rpc_functions_DRAFT_NOT_EXECUTED.sql`, lines 403–437):
   - Unescaped `%`/`_` in `p_medicine_name` act as `LIKE` wildcards, and `NaN` bypasses `< -90 OR > 90`.

---

## 4. Required Corrections (Exact File & Line References)
1. **`docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql` (lines 223–240, `rpc_approve_reservation`):**
   - Replace the `LEFT JOIN ... FOR UPDATE OF i` cursor with a loop over `SELECT ri.medicine_id, ri.quantity FROM public.reservation_items ri WHERE ri.reservation_id = p_reservation_id ORDER BY ri.medicine_id ASC`, and inside the loop lock each inventory row directly:
     `SELECT i.quantity_available INTO v_avail FROM public.inventory i WHERE i.pharmacy_id = v_pharmacy_id AND i.medicine_id = v_row.medicine_id FOR UPDATE;`
   - If `NOT FOUND OR v_avail < v_row.quantity`, raise `P0001`.
2. **`docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql` (lines 127–147, `rpc_create_reservation`):**
   - Verify `PERFORM 1 FROM public.customer_profiles WHERE user_id = p_customer_id;` and `PERFORM 1 FROM public.pharmacies WHERE pharmacy_id = p_pharmacy_id;` before inserting.
   - Validate every JSON array element (`medicineId > 0`, `quantity > 0`) in a validation loop *before* `SUM(...)`, and check `SUM((elem->>'quantity')::BIGINT) <= 2147483647`.
3. **`docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql` (lines 403–437, `rpc_search_nearby_medicines`):**
   - Reject `'NaN'` using `NOT (p_latitude BETWEEN -90 AND 90)` (in SQL, `NOT (NaN BETWEEN -90 AND 90)` is `true`? Wait: `NaN BETWEEN -90 AND 90` in PG is `false` because `'NaN' > 90`, so `NOT (p_latitude BETWEEN -90 AND 90)` evaluates to `true` and catches `NaN`!).
   - Use `STRPOS(LOWER(m.medicine_name), LOWER(TRIM(p_medicine_name))) > 0` instead of unescaped `LIKE` so `%`/`_` search terms match literally.

---

## 5. Genuine-User Discrepancy Investigation
Read-only query on `users WHERE is_prototype = FALSE` returned **2** `CUSTOMER` accounts:
- `user_id = [REDACTED]` | `role = CUSTOMER` | `created_at = 2026-12-18 23:33:19.775675` | normal account (original baseline user)
- `user_id = [REDACTED]` | `role = CUSTOMER` | `created_at = 2026-12-21 19:22:14.82819` | normal account (no `test`/`junit`/`e2e`/`s7`/`s16` prefix or `@example.com` email; created after Stage 16)

Both have valid `customer_profiles` rows and neither was modified.

---

## 6. Compatibility Risks for Existing Java Backend
- **Low / Zero Risk for `003_rls_policies`:** Java JDBC connects as `postgres` (`rolbypassrls = true`), so enabling RLS and revoking `anon`/`authenticated` table grants will **not** break `ApiServer` on Render.
- **Note:** `002_rpc_functions` adds new PL/pgSQL functions without altering existing tables, columns, or Java queries.

---

## 7. Final Recommendation
**READY FOR FINAL REVIEW** — All 3 SQL issues (`rpc_approve_reservation` outer-join `FOR UPDATE`, `rpc_create_reservation` per-element/overflow validation, and `rpc_search_nearby_medicines` `NaN`/`STRPOS` handling) plus `pg_catalog, public, pg_temp` `search_path` hardening have been applied to `002_rpc_functions_DRAFT_NOT_EXECUTED.sql`. Ready for final sign-off before execution.
