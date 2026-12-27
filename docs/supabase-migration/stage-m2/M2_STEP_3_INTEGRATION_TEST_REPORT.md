# MedFinder — Stage M2 Step 3: Local Integration & Compatibility Test Report

**Date:** 2026-12-24  
**Live Supabase / Production Changes:** **NONE** (Zero connections, queries, or deployments against live Supabase, Render, Java, or mobile)

---

## 1. Test Environment & Versions

- **PostgreSQL:** `PostgreSQL 17.12 on x86_64-windows` (disposable local cluster on `127.0.0.1:55433`, database `medfinder_m2_step3`, cleaned up after testing).
- **Edge Runtime:** `Deno 2.9.10` / `TypeScript 6.0.3` (`Deno.serve` on `127.0.0.1:55480`).
- **Java Runtime:** `Java 22.0.2` (`target/classes` compiled classes from existing backend, unmodified).

---

## 2. Local Supabase / PostgREST Infrastructure Status

- **Docker & Supabase CLI:** Not installed on this Windows host (`docker` and `supabase` commands unavailable).
- **PostgREST Binary:** Not installed locally (`winget search postgrest` returned no package).
- **Alternative Executed:**
  1. **Real PostgreSQL 17.12 + Real Deno HTTP Server (`Deno.serve`):** `createMedfinderHandler` was served over real HTTP (`127.0.0.1:55480`) and connected via `deno-postgres` (`SET ROLE service_role`) to a disposable PostgreSQL 17.12 instance restored from `medfinder_pre_m1_20261221_212015Z.dump` with `002` and `003` applied.
  2. **PostgREST Wire-Format Unit Test:** `createPostgrestDbClient` (`db.ts`) was tested with a `fetch` interceptor verifying `/rest/v1/rpc/*` paths, `apikey`/`Authorization` headers, and `PgError` extraction.
  - **Limitation:** Because no live PostgREST binary is installed locally, PostgREST's own HTTP translation layer was **not** executed end-to-end against a running PostgREST process.

---

## 3. Database Setup & Synthetic Test Data

- Restored `medfinder_pre_m1_20261221_212015Z.dump` (`172` users, `170` prototype pharmacies, `40` medicines, `1,700` inventory rows) into `medfinder_m2_step3`, created `anon`, `authenticated`, `service_role` (`BYPASSRLS`), and `untrusted_user`, and applied `002_rpc_functions_DRAFT_NOT_EXECUTED.sql` and `003_rls_policies_DRAFT_NOT_EXECUTED.sql`.
- All integration tests used freshly registered synthetic accounts (`IntCustA_*`, `IntCustB_*`, `IntPharmA_*`, `IntPharmB_*`) and prototype account `[REDACTED TEST USERNAME]` for prototype login-block testing. Production customer accounts [REDACTED ACCOUNT IDS] were **not** used.

---

## 4. RPC Compatibility Results (Real PostgreSQL 17.12)

All 7 deployed RPCs were executed via `medfinder-api` over HTTP against real PostgreSQL 17.12 (`SET ROLE service_role`):
- `rpc_register_customer` (`201` + `409` on case-insensitive duplicate) — **PASS**
- `rpc_register_pharmacy` (`201`) — **PASS**
- `rpc_create_reservation` (`201`, duplicate merging, price snapshot) — **PASS**
- `rpc_approve_reservation` (`200`, stock deduction, `409` on insufficient stock) — **PASS**
- `rpc_reject_reservation` (`200`) — **PASS**
- `rpc_cancel_reservation` (`200`) — **PASS**
- `rpc_search_nearby_medicines` (`200` on valid coords, `400` on `lat=91`, snake_case→camelCase + `available` adapter) — **PASS**

---

## 5. Authentication Compatibility Results (Real Java 22 ↔ Deno 2.9.10)

Executed bidirectional cross-runtime verification between `com.medfinder.util.PasswordUtil` / `com.medfinder.security.TokenService` (Java 22) and `supabase/functions/medfinder-api/auth.ts` (Deno 2.9.10):
- Java-generated `PBKDF2WithHmacSHA256` hash (`120,000` iterations, `16`-byte salt, `256`-bit key) verified by Deno `verifyPassword` — **PASS** (`DENO_VERIFIED_JAVA_OK=true`)
- Deno-generated `hashPassword` verified by Java `PasswordUtil.verifyPassword` — **PASS** (`JAVA_VERIFIED_DENO_OK=true`)
- Java-generated `TokenService.generateToken` verified by Deno `verifyToken` — **PASS**
- Deno-generated `generateToken` verified by Java `TokenService.verifyToken` — **PASS**
- Prototype account (`[REDACTED TEST USERNAME]`) login rejected with `401` — **PASS**

---

## 6. HTTP Route Results (23/23 Routes Over Real HTTP)

All 23 routes were exercised over HTTP (`fetch` → `Deno.serve` → real PostgreSQL 17.12):
- `GET /api/health` (`200`) & `OPTIONS` (`204`) — **PASS**
- `POST /api/auth/register/customer` (`201`, `409` duplicate) — **PASS**
- `POST /api/auth/register/pharmacy` (`201`) — **PASS**
- `POST /api/auth/login` (`200`, `401` prototype) — **PASS**
- `GET /api/medicines/search`, `category`, `available`, `compare`, `catalog` (`200`) — **PASS**
- `GET /api/medicines/nearby` (`200` `lat/lon/radiusKm` adapter, `400` `lat=91`, `200` `address` fallback) — **PASS**
- `POST /api/medicines/catalog` (`201`) — **PASS**
- `POST /api/pharmacy/inventory`, `GET`, `PATCH .../price`, `PATCH .../stock`, `DELETE` (`201`/`200`) — **PASS**
- `POST /api/reservations`, `GET /customer`, `GET /pharmacy?status=`, `GET /{id}`, `PATCH .../approve`, `PATCH .../reject`, `PATCH .../cancel` (`201`/`200`/`409`/`403`) — **PASS**

---

## 7. Security & Authorization Results

- Missing/invalid/expired tokens rejected (`401`); tampered signatures rejected (`401`).
- `CUSTOMER` blocked from pharmacy inventory/catalog-create/approve/reject (`403`).
- Cross-customer reservation `GET` and `cancel` rejected (`403`); cross-pharmacy `approve` rejected (`403`).
- Client-supplied `customerId` ignored in favor of verified token `userId`.
- Oversized body (`> 64 KB`) rejected (`413`); malformed JSON rejected (`400`); no secrets or stack traces in responses.

---

## 8. Concurrency & Transaction Results (Real PostgreSQL 17.12)

- **Parallel Approval Race:** Two simultaneous HTTP `PATCH /api/reservations/{id}/approve` requests each requesting `3` units when `quantity_available = 4`: one returned `200 APPROVED` and one returned `409 Conflict`, with final `quantity_available = 1` in PostgreSQL (`0` overselling).

---

## 9. Test Counts by Category

| Category | Passed | Failed | Notes |
| :--- | ---: | ---: | :--- |
| **Unit / Mocked Wire-Format & Security (`index.test.ts`)** | 4 | 0 | Mock `DbClient` + `fetch` stub for PostgREST wire format |
| **HTTP 23-Route + Real PostgreSQL 17.12 Integration (`pg_integration.test.ts`)** | 1 suite (23 routes) | 0 | Real `Deno.serve` + real PG 17.12 (`service_role`) + concurrency race |
| **Cross-Runtime Auth Parity (Java 22 ↔ Deno 2.9.10)** | 2 directions | 0 | Bidirectional PBKDF2 + HMAC-SHA256 verification |
| **Live PostgREST Process Integration** | 0 | 0 | **Not Verified locally** (PostgREST/Docker not installed) |

---

## 10. Failed, Skipped, or Unverified Tests

- **Unverified Locally:** End-to-end execution against a live **PostgREST** HTTP server (`supabase start` / `postgrest`) could not run locally because Docker, Supabase CLI, and PostgREST are not installed on this machine.

---

## 11. Remaining Issues & Recommended Fixes

1. **PostgREST Smoke Test Required on First Deploy:** Before switching the mobile `API_BASE_URL` away from Render, deploy `medfinder-api` with `--no-verify-jwt` (`verify_jwt = false`) and run a read-only + synthetic smoke test against the live Supabase PostgREST gateway to confirm `db.ts` PostgREST query syntax (`ilike`, embedded `!inner` joins, and scalar `JSONB` RPC unwrapping) in production.

---

**Final Verdict:** **`PARTIAL VALIDATION — MORE TESTING REQUIRED`** *(All 23 HTTP routes, real PostgreSQL 17.12 RPCs/concurrency, and Java↔Deno auth parity passed; live PostgREST gateway wire-format remains to be smoke-tested in Supabase Edge Runtime before mobile cutover.)*
