# MedFinder — Stage M2 Step 6: Final Production Readiness & Security Audit Report

**Date:** 2026-12-24
**Project:** `tdiynosmwyymepalvvdn` (`medfinder`, `eu-central-1`)
**Edge Function:** `medfinder-api` (`https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`)
**Fallback Backend:** `https://medfinder-api1.onrender.com` (Active; Mobile app still points to Render)

---

## 1. Executive Summary
The `medfinder-api` Supabase Edge Function is deployed (`ACTIVE`, `version: 1`, `verify_jwt: false`), implements the 23 distinct routes in the Java API contract, enforces custom HMAC-SHA256 + PBKDF2 authentication, and preserves M1 RLS/RPC security boundaries. The original Step 6 read-only check recorded this production baseline: `172` users (`170` prototype, `2` genuine), `2` customer profiles, `170` pharmacies, `40` medicines, `1,700` inventory rows, `0` reservations, and `0` reservation items. `M2_STEP_7B_COMPLETE_PHYSICAL_WORKFLOW_REPORT.md` later documented the same final counts after cleanup. This report correction did not perform a new production check. Mobile cutover requires updating only the API base URL in `mobile/src/services/apiConfig.ts` and `mobile/eas.json`.

---

## 2. Scope & Safety Restrictions
Read-only audit only. No source files, configuration, secrets, Render services, mobile URLs, database objects, or Git state were modified, and no production writes or test account registrations were performed.

---

## 3. Previous-Stage Evidence Reviewed
- `M2_STEP_1_EDGE_FUNCTION_COMPATIBILITY_AUDIT.md` (23-route contract, 4 adapters, crypto parity)
- `M2_STEP_2_EDGE_FUNCTION_IMPLEMENTATION_REPORT.md` (modular Deno TypeScript implementation)
- `M2_STEP_3_INTEGRATION_TEST_REPORT.md` (local PostgreSQL 17.12 23-route + concurrency + Java↔Deno parity)
- `M2_STEP_4_EDGE_RUNTIME_SMOKE_TEST_REPORT.md` (13 hosted public/auth/gateway smoke tests)
- `M2_STEP_5_AUTHENTICATED_VALIDATION_REPORT.md` (hosted synthetic customer/pharmacy registration, login, read-only routes, cross-role `403`, and cleanup)

---

## 4. Deployed Function & Configuration Details
- **Slug / Name:** `medfinder-api` (`deployment/function ID: [REDACTED; original value unavailable locally]`)
- **Status / Version:** `ACTIVE`, `version: 1`, `verify_jwt: false`, `import_map: false`
- **Local Config (`supabase/config.toml`):** `[functions.medfinder-api] verify_jwt = false`
- **Secrets Configured (names only):** `API_TOKEN_SECRET`, `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`

---

## 5. Audit Areas Summary

| Audit Area | Status | Evidence Basis |
|---|---|---|
| **1. Source & Deployment Consistency** | **PASS** | `supabase functions list` (`ACTIVE`, `v1`, `verify_jwt: false`), `secrets list` (`API_TOKEN_SECRET` set), local `deno check` & `deno test` (`4/4` pass), source inspection (no hardcoded secrets/test routes). |
| **2. API Compatibility (23 Routes)** | **PASS** | Source inspection vs M2 Step 1 audit (23 distinct routes; 4 compatibility adapters attached to routes, not additional endpoints) + Step 3 real PG 17.12 HTTP tests + Step 4/5 hosted checks. |
| **3. Authentication & Authorization** | **PASS** | Source inspection (`auth.ts`, `router.ts`) + Step 3 Java↔Deno PBKDF2/HMAC parity + Step 4/5 hosted `401`/`403` & prototype checks. |
| **4. Database Security & RPC Usage** | **PASS** (read-only) / **NOT TESTED** (hosted write RPCs) | Live `pg_class` (`relrowsecurity = t` on 7 tables), `pg_proc` (`service_role` only on 7 RPCs), `db.ts` inspection. Hosted write RPCs intentionally not mutated in prod. |
| **5. Input Validation & Error Handling** | **PASS** | Source inspection (`router.ts`, `errors.ts`) + local `deno test` (`413`, `400`, invalid coords) + hosted `lat=91` (`400`) & `401` checks. |
| **6. Operational Readiness** | **PARTIAL** | Hosted `GET /api/health` & PostgREST queries pass; stateless isolates lack cross-instance `429` rate limiting and are subject to Supabase Free-plan cold starts/quotas. |
| **7. Mobile Compatibility & Cutover** | **PASS** | `apiClient.ts`, `apiConfig.ts`, `eas.json` inspection: `fetch` + `Authorization: Bearer` + `60_000ms` timeout are compatible; `PRODUCTION_API_URL` & `eas.json` still point to Render. |
| **8. Production Data Preservation** | **PASS** | Original Step 6 live read-only SQL check recorded `172` users (`170` prototype, `2` genuine), `2` profiles, `170` pharmacies, `40` medicines, `1,700` inventory rows, and `0` reservations/items; `M2_STEP_7B_COMPLETE_PHYSICAL_WORKFLOW_REPORT.md` later documented the same final baseline after cleanup. No new check was performed for this correction. |

---

## 6. API Compatibility Findings (All 23 Routes)
The contract count is 23 distinct method/path routes, grouped here as 10 public, 4 customer, and 9 pharmacy routes. The customer subtotal includes the shared `GET /api/reservations/{id}` route, which the contract authorizes for either `CUSTOMER` or `PHARMACY`; it is listed only once to avoid double-counting. The four compatibility adapters are transformations or error mapping attached to existing routes, not additional routes: customer registration, pharmacy registration, nearby search, and reservation creation.

- **Public Routes (10):** `GET /api/health`, `POST /api/auth/register/customer` (Adapter 1), `POST /api/auth/register/pharmacy` (Adapter 2), `POST /api/auth/login`, `GET /api/medicines/search`, `GET /api/medicines/category`, `GET /api/medicines/available`, `GET /api/medicines/compare`, `GET /api/medicines/nearby` (Adapter 3), `GET /api/medicines/catalog` — **PASS** (verified by source inspection, local PG 17.12, and hosted smoke tests; registration adapters verified in Step 5).
- **Customer Routes (4):** `POST /api/reservations` (Adapter 4 — **PASS** locally, **NOT TESTED** in hosted prod to avoid writes), `GET /api/reservations/customer` (**PASS** hosted), `GET /api/reservations/{id}` (**PASS** hosted `404` & local PG), `PATCH /api/reservations/{id}/cancel` (**PASS** locally, **NOT TESTED** hosted).
- **Pharmacy Routes (9):** `POST /api/medicines/catalog`, `GET /api/reservations/pharmacy` (**PASS** hosted), `PATCH /api/reservations/{id}/approve` and `PATCH /api/reservations/{id}/reject` (**PASS** locally, **NOT TESTED** hosted), `GET /api/pharmacy/inventory` (**PASS** hosted), `POST /api/pharmacy/inventory`, `DELETE /api/pharmacy/inventory/{medicineId}`, `PATCH /api/pharmacy/inventory/{medicineId}/price`, and `PATCH /api/pharmacy/inventory/{medicineId}/stock` (**PASS** locally, **NOT TESTED** hosted).

---

## 7. Authentication & Authorization Findings
- **PASS:** `PBKDF2WithHmacSHA256` (`120,000` iterations, `16`-byte salt, `256`-bit key, `pbkdf2_sha256$...`) and `HMAC-SHA256` tokens (`userId:ROLE:iat:exp`) match Java bit-for-bit (proven in Step 3).
- **PASS:** `verify_jwt = false` does not expose protected routes; `requireAuth(req)` + `requireRole(...)` + `resolveOwnedPharmacy(...)` run before data access on every protected route, deriving identity strictly from the verified token.
- **PASS:** `is_prototype = TRUE` users are unconditionally rejected with `401` on login (verified hosted in Step 4).

---

## 8. Database Security Findings
- **PASS:** `SUPABASE_SERVICE_ROLE_KEY` is read exclusively from `Deno.env` on the server and never sent to clients or logged.
- **PASS:** Live PostgreSQL confirms `relrowsecurity = t` on all 7 tables and `proacl = {postgres=X/postgres,service_role=X/postgres}` on all 7 `rpc_*` functions.
- **NOT TESTED (Hosted):** Hosted PostgREST write-RPC execution (`rpc_create_reservation`, `rpc_approve_reservation`, `rpc_reject_reservation`, `rpc_cancel_reservation`) was not run against production to preserve clean production state (validated against local PostgreSQL 17.12 in M2 Step 3).

---

## 9. Input Validation & Error-Handling Findings
- **PASS:** `64 KB` body limit (`413`), malformed JSON (`400`), bounded text/numeric/coordinate checks (`400`), `405` on wrong HTTP methods, `404` on unknown routes, and generic `500` without stack traces or SQL leaks.

---

## 10. Mobile Compatibility & Cutover Readiness
- **PASS:** `mobile/src/services/apiClient.ts` uses `fetch` with `Accept: application/json`, `Content-Type: application/json`, `Authorization: Bearer <token>`, and a `60_000ms` `AbortController` timeout (well-suited for Edge cold starts).
- **Cutover Target URL:** `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`
- **Current State:** `mobile/src/services/apiConfig.ts` (`PRODUCTION_API_URL`) and `mobile/eas.json` (`preview.env.EXPO_PUBLIC_API_URL` and `production.env.EXPO_PUBLIC_API_URL`) still point to `https://medfinder-api1.onrender.com`.

---

## 11. Production Data Preservation Results
The original M2 Step 6 read-only query recorded the following baseline. The earlier `M1_STEP_7_PRODUCTION_DEPLOYMENT_REPORT.md` documents the same baseline, and `M2_STEP_7B_COMPLETE_PHYSICAL_WORKFLOW_REPORT.md` later documented the same counts after cleanup. This documentation correction did not access production or repeat the query.

| Table | Recorded count |
|---|---:|
| `users` | 172 (170 prototype, 2 genuine) |
| `customer_profiles` | 2 |
| `pharmacies` | 170 |
| `medicines` | 40 |
| `inventory` | 1,700 |
| `reservations` | 0 |
| `reservation_items` | 0 |

Individual genuine-account identifiers are omitted.

---

## 12. Outstanding Risks & Limitations
1. **Hosted Write-RPC PostgREST Paths:** Reservation creation/approval/rejection/cancellation and inventory mutations have not been executed against the live hosted PostgREST gateway (validated locally against PG 17.12 + mocked PostgREST).
2. **No Distributed Rate Limiting (`429`):** Stateless Edge isolates do not share Java's in-memory `RateLimiter` for `/api/auth/login` and `/api/auth/register/*`.
3. **Supabase Free-Plan Constraints:** Subject to cold starts and Free-plan invocation/egress quotas; keep Render active as fallback during cutover.

---

## 13. Exact Files Requiring Changes at Cutover (Not Modified Now)
1. `mobile/src/services/apiConfig.ts` — update `PRODUCTION_API_URL` to `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`.
2. `mobile/eas.json` — update `build.preview.env.EXPO_PUBLIC_API_URL` and `build.production.env.EXPO_PUBLIC_API_URL` to `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`.

---

## 14. Recommended Next Stage
Proceed to **M2 Step 7 (Mobile API Cutover & Post-Cutover Verification)** only after reviewing the three limitations above, keeping Render running as a warm fallback until post-cutover end-to-end mobile verification (including a full reservation + inventory smoke test) passes.

---

## Final Verdict

**`PRODUCTION READINESS PASSED WITH LIMITATIONS`**

All security, authentication, API compatibility, and data-preservation checks pass; the two limitations (unexercised hosted write-RPCs due to production non-mutation rules, and absence of cross-isolate `429` rate limiting) are documented and manageable with a post-cutover smoke test while keeping Render as fallback.
