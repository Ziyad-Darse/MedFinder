# MedFinder — Stage M2 Step 4: Supabase Edge Runtime Smoke Test Report

## 1. Deployment Date & Time (UTC)
- **Secret Configuration (`API_TOKEN_SECRET`):** `2026-12-24T12:51:21Z`
- **Function Deployment (`medfinder-api`):** `2026-12-24T12:51:23Z`
- **Hosted Smoke Tests:** `2026-12-24T12:52:08Z` – `2026-12-24T12:52:13Z`

## 2. Function Name & Deployment Result
- **Function Name:** `medfinder-api`
- **Project:** `tdiynosmwyymepalvvdn` (`medfinder`, `eu-central-1`)
- **Result:** **DEPLOYED (`ACTIVE`, version `1`)**
- **Endpoint Base URL:** `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`

## 3. Configuration Verification
- `supabase/config.toml`: `[functions.medfinder-api]` has `verify_jwt = false`.
- Deployed function metadata (`supabase functions list`): `verify_jwt: false`, `status: "ACTIVE"`.
- Custom HMAC-SHA256 bearer authentication is enforced inside `medfinder-api` (`auth.ts` / `router.ts`) on all protected routes.
- `SUPABASE_SERVICE_ROLE_KEY` is accessed strictly server-side via `Deno.env.get` and is not embedded in source code or mobile configuration.
- All 23 documented routes remain implemented in `router.ts`.

## 4. Required Secret Names Configured (Values Omitted)
- `API_TOKEN_SECRET` (configured via `--env-file` from existing environment secret; value not printed)
- `SUPABASE_URL` (pre-configured Supabase project secret)
- `SUPABASE_SERVICE_ROLE_KEY` (pre-configured Supabase project secret)

## 5. Hosted HTTP Smoke-Test Results

| Test | Method & Path | HTTP Status | Observed Result |
|---|---|---:|---|
| CORS preflight | `OPTIONS /api/health` | `204` | `Access-Control-Allow-Origin: *`, `X-Frame-Options: DENY` |
| Health check | `GET /api/health` | `200` | `{"status":"UP","service":"MedFinder API","timestamp":...}` |
| Medicine search | `GET /api/medicines/search?name=Amoxicillin` | `200` | `Array(len=82)` |
| Category search | `GET /api/medicines/category?category=Antibiotic` | `200` | `Array(len=585)` |
| Catalog search | `GET /api/medicines/catalog?name=Amoxicillin` | `200` | `Array(len=2)` |
| Available search | `GET /api/medicines/available?name=Amoxicillin` | `200` | `Array(len=74)` |
| Price compare | `GET /api/medicines/compare?name=Amoxicillin%20500mg%20capsules` | `200` | `Array(len=0)` (exact match query) |
| Nearby search (valid) | `GET /api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm=10` | `200` | `Array(len=64)` (`distanceKm` + `available` present) |
| Nearby search (invalid) | `GET /api/medicines/nearby?name=Amoxicillin&lat=91&lon=38.78` | `400` | `Query parameter 'lat' must be between -90 and 90.` |
| Login (invalid user) | `POST /api/auth/login` | `401` | `Invalid credentials.` |
| Login (prototype user) | `POST /api/auth/login` (`[REDACTED TEST USERNAME]`) | `401` | `Invalid credentials.` |
| Protected route (no token) | `GET /api/reservations/customer` | `401` | `Missing Authorization header.` (rejected by function) |
| Protected route (malformed token) | `GET /api/pharmacy/inventory` | `401` | `Malformed authentication token.` (rejected by function) |

## 6. Gateway & PostgREST Verification
- Supabase gateway accepted all unauthenticated public requests and custom-auth requests with `verify_jwt = false`.
- Unauthenticated `GET /api/reservations/customer` returned `{"status":401,"error":"Unauthorized","message":"Missing Authorization header.",...}`, confirming rejection by `medfinder-api` rather than the Supabase gateway.
- PostgREST queries (`search`, `category`, `catalog`, `available`, `compare`) and `rpc_search_nearby_medicines` (`64` rows) succeeded end-to-end using `service_role` without RLS blocking authorized Edge Function operations.

## 7. CORS & Error-Handling Results
- `OPTIONS /api/health` returned `204` with `Access-Control-Allow-Origin: *`.
- All JSON responses returned `Content-Type: application/json; charset=UTF-8`, `X-Frame-Options: DENY`, and standard `ErrorResponse` JSON on `400`/`401` with zero stack traces, SQL details, hashes, or tokens.

## 8. Security Findings
- No secrets, passwords, hashes, or tokens appeared in responses or logs.
- Prototype account (`[REDACTED TEST USERNAME]`) login was rejected with `401`.
- Protected routes enforced Bearer token presence and format inside `medfinder-api`.

## 9. Production Database Baseline After Testing (Read-Only Check)

| Table | Total Rows | Prototype / Estimated | Genuine / Non-Estimated |
| :--- | ---: | ---: | ---: |
| `users` | 172 | 170 | 2 |
| `customer_profiles` | 2 | — | 2 |
| `pharmacies` | 170 | 170 | 0 |
| `medicines` | 40 | — | — |
| `inventory` | 1,700 | 1,700 | 0 |
| `reservations` | 0 | — | — |
| `reservation_items` | 0 | — | — |

- Genuine customer accounts [REDACTED ACCOUNT IDS] remain intact (`role = CUSTOMER`, `is_prototype = false`, `has_profile = true`).

## 10. Tests Not Performed & Why
- **Authenticated Success-Path Routes (`NOT TESTED`):** Creating synthetic accounts, logging in with a real non-prototype user, creating/approving/rejecting/cancelling reservations, and mutating inventory/catalog in production were **not** performed because Task 5 prohibits creating accounts, modifying data, or using genuine accounts [REDACTED ACCOUNT IDS].

## 11. Remaining Risks
1. **Authenticated Write/RPC Paths in Hosted PostgREST:** `POST /api/auth/register/*`, `POST /api/reservations`, `PATCH /api/reservations/*`, and `/api/pharmacy/inventory` CRUD have not yet been executed against the hosted PostgREST gateway (only against local PostgreSQL 17.12 and mocked PostgREST).
2. **Stateless Rate Limiting:** In-memory rate limiting (`429`) from Java is not replicated in stateless Edge Function isolates.

## 12. Render & Mobile Status Confirmation
- **Render Backend:** Remains active and unmodified.
- **Mobile App (`mobile/src/services/apiConfig.ts`):** Still points to `https://medfinder-api1.onrender.com` (unmodified).

---

**Final Verdict:** **`PARTIAL SMOKE TEST — AUTHENTICATED VALIDATION REQUIRED`**

Stopping here and awaiting your review before any authenticated validation or mobile cutover.
