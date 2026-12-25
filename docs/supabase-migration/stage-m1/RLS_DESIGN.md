# MedFinder Stage M1 — Row Level Security (RLS) Design

> **Historical draft artifact:** [003_rls_policies_DRAFT_NOT_EXECUTED.sql](file:///C:/Users/ZIYAD/Desktop/MedFinder/docs/supabase-migration/stage-m1/003_rls_policies_DRAFT_NOT_EXECUTED.sql) retains its original draft filename. The [M1 Step 7 production deployment report](./M1_STEP_7_PRODUCTION_DEPLOYMENT_REPORT.md) records that this exact, hash-matched script was subsequently executed successfully in production. The filename describes its original status, not the current deployment status. Do not execute this script again as part of this documentation correction.

---

## 1. Compatibility with Existing Java JDBC Backend
- Verified in `InspectLiveSchema`:
  - Java JDBC connects as **`postgres`** (`rolbypassrls = true`, `rolsuper = false`).
  - Supabase Edge Functions connect using **`service_role`** (which also bypasses RLS).
- **Conclusion:** The M1 Step 7 deployment report records RLS enabled on all 7 tables and `anon`/`authenticated` table DML privileges revoked. Its verification supports that this configuration does **NOT** break the existing Java `ApiServer` on Render during parallel migration or rollback; this document correction does not repeat that verification.

---

## 2. Target Architecture Security Model
`Android APK -> Supabase Edge Functions (with MedFinder HMAC-SHA256 Bearer token) -> PostgreSQL (service_role / SECURITY DEFINER RPCs)`

- The Android APK **never** holds the `service_role` key and **never** queries Supabase tables directly via PostgREST.
- The deployed configuration recorded in the M1 Step 7 report uses `ALTER TABLE ... ENABLE ROW LEVEL SECURITY` with **zero permissive `anon`/`authenticated` policies** (default-deny) plus `REVOKE ALL ON TABLE ... FROM anon, authenticated`. This ensures that even if the project URL and public `anon` key are known, **no unauthenticated PostgREST access is possible** to `users.password_hash`, `customer_profiles`, `reservations`, `pharmacies`, `medicines`, or `inventory`.
