# MedFinder — Stage M2 Step 2: Edge Function Implementation Report

**Date:** 2026-12-24  
**Runtime:** Deno 2.9.10 (TypeScript 6.0.3)  
**Deployment Status:** Local only (NOT deployed; mobile URL, Render, Java, and live Supabase untouched)

---

## 1. Files Created

| File | Purpose |
| :--- | :--- |
| `supabase/config.toml` | Configures `[functions.medfinder-api]` with `verify_jwt = false`. |
| `supabase/functions/medfinder-api/index.ts` | Deno `Deno.serve` entrypoint reading `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `API_TOKEN_SECRET`, `API_TOKEN_TTL_SECONDS`, `API_ALLOWED_ORIGINS`. |
| `supabase/functions/medfinder-api/router.ts` | HTTP router, input validation, CORS/security headers, 4 adapter handlers, and all 23 routes. |
| `supabase/functions/medfinder-api/auth.ts` | Web Crypto `PBKDF2WithHmacSHA256` (`120,000` iterations, `16`-byte salt, `256`-bit key) and `HMAC-SHA256` token signing/verification (`userId:ROLE:iat:exp`). |
| `supabase/functions/medfinder-api/db.ts` | `DbClient` interface, DTOs, and PostgREST `fetch` client using `SUPABASE_SERVICE_ROLE_KEY`. |
| `supabase/functions/medfinder-api/errors.ts` | `ApiError`, `PgError`, and `ErrorResponseDto` (`{status, error, message, timestamp}`). |
| `supabase/functions/medfinder-api/index.test.ts` | Automated Deno test suite using an in-memory stateful mock `DbClient`. |

---

## 2. Implemented Route Inventory (23 Routes)

All 23 routes from `M2_STEP_1_EDGE_FUNCTION_COMPATIBILITY_AUDIT.md` are implemented in `router.ts`, with `OPTIONS` preflight returning `204`, wrong methods returning `405`, and unknown paths returning `404`:
- **Health:** `GET /api/health`
- **Auth:** `POST /api/auth/register/customer`, `POST /api/auth/register/pharmacy`, `POST /api/auth/login`
- **Medicine Search & Catalog:** `GET /api/medicines/search`, `GET /api/medicines/category`, `GET /api/medicines/available`, `GET /api/medicines/compare`, `GET /api/medicines/nearby`, `GET /api/medicines/catalog`, `POST /api/medicines/catalog`
- **Reservations:** `POST /api/reservations`, `GET /api/reservations/customer`, `GET /api/reservations/pharmacy`, `GET /api/reservations/{id}`, `PATCH /api/reservations/{id}/approve`, `PATCH /api/reservations/{id}/reject`, `PATCH /api/reservations/{id}/cancel`
- **Pharmacy Inventory:** `GET /api/pharmacy/inventory`, `POST /api/pharmacy/inventory`, `PATCH /api/pharmacy/inventory/{medicineId}/price`, `PATCH /api/pharmacy/inventory/{medicineId}/stock`, `DELETE /api/pharmacy/inventory/{medicineId}`

---

## 3. Authentication Implementation

- **PBKDF2 (`auth.ts`):** `crypto.subtle` PBKDF2-HMAC-SHA256 (`120,000` iterations, `16`-byte random salt, `256`-bit key) producing/verifying `pbkdf2_sha256$120000$<base64Salt>$<base64Hash>` with constant-time byte comparison (`constantTimeEqual`).
- **Prototype Block:** `POST /api/auth/login` unconditionally returns `401 Invalid credentials.` if `user.isPrototype === true`.
- **HMAC Tokens (`auth.ts`):** `base64urlNoPad(userId:ROLE:iat:exp).base64urlNoPad(HMAC_SHA256(API_TOKEN_SECRET, encodedPayload))` with `3600s` default TTL, `30s` future clock-skew tolerance, and `CUSTOMER` / `PHARMACY` role validation.
- **Gateway Config (`supabase/config.toml`):** `verify_jwt = false` so Supabase's gateway does not reject public routes or custom HMAC bearer tokens.

---

## 4. Database Access & RPC Mapping

- **Transactional RPCs (via `/rest/v1/rpc/*` with `service_role`):** `rpc_register_customer`, `rpc_register_pharmacy`, `rpc_create_reservation`, `rpc_approve_reservation`, `rpc_reject_reservation`, `rpc_cancel_reservation`, `rpc_search_nearby_medicines`.
- **Read-Only & Inventory CRUD:** Parameterized PostgREST queries with wildcard escaping (`escapePostgrestLike`) and `service_role` authorization.
- **Identity Derivation:** `customerId` and `ownerUserId` are always derived from the verified bearer token (`auth.userId`), never from client request bodies.

---

## 5. Handling of the Four Adapter Endpoints

1. **`POST /api/auth/register/customer`:** Validates request fields, hashes password with `hashPassword()`, calls `rpc_register_customer`, signs HMAC token, returns `201 AuthResponse`.
2. **`POST /api/auth/register/pharmacy`:** Validates request fields, hashes password with `hashPassword()`, calls `rpc_register_pharmacy`, signs HMAC token, returns `201 AuthResponse`.
3. **`GET /api/medicines/nearby`:** In `lat/lon` mode, validates finite coordinates and optional positive `radiusKm`, calls `rpc_search_nearby_medicines`, and maps snake_case rows to camelCase `MedicineSearchResultDto` with `available: available_quantity > 0`. In `address` mode, falls back to parameterized `searchAvailableByNameAndAddress`.
4. **`POST /api/reservations`:** Validates `1..50` items, positive IDs/quantities, and integer overflow (`<= 2147483647`), calls `rpc_create_reservation(auth.userId, pharmacyId, items)`, and maps `P0002` to `404` and `22023` to `400`.

---

## 6. Security Implementation

- Standard headers on all responses: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control: no-store`, and CORS headers.
- `64 KB` request body limit (`413 Payload Too Large`).
- Cross-customer and cross-pharmacy ownership checks enforced on reservation details, approvals, rejections, cancellations, and inventory mutations.
- Generic `500` error response for unexpected errors; no passwords, hashes, tokens, or `SUPABASE_SERVICE_ROLE_KEY` logged or returned.

---

## 7. Test Results & Counts

- **`deno check supabase/functions/medfinder-api/index.ts`:** **PASS** (0 type errors).
- **`deno test supabase/functions/medfinder-api/index.test.ts`:** **PASS** (`2 passed | 0 failed`, `401ms`), using an **in-memory mock `DbClient`** (not a live database):
  - Test 1 (`Auth: PBKDF2 hashing & verification parity + prototype/token checks`): verified PBKDF2 hashing/verification, valid HMAC token generation/verification, expired token rejection, and tampered signature rejection.
  - Test 2 (`Router: Full 23-route, adapter, CORS, auth, and security end-to-end suite`): verified all 23 routes, `OPTIONS` (`204`), `405`, `404`, duplicate case-insensitive registration (`409`), prototype login block (`401`), role enforcement (`403`), cross-customer/cross-pharmacy isolation (`403`), reservation merge/approve/reject/cancel (`201`/`200`/`409`), nearby `lat/lon` adapter + `address` fallback, and inventory CRUD.

---

## 8. Incomplete or Unverified Behavior (Local Mock Scope)

1. **Live PostgREST Wire Format:** `createPostgrestDbClient` (`db.ts`) was typechecked (`deno check`) but not executed against a live PostgREST instance in Step 2 (no live/production calls allowed).
2. **Cross-Runtime PBKDF2 Vector:** Verified Deno-to-Deno PBKDF2 round-trip; live verification against a real Java-generated hash in `public.users` occurs during Step 3/4 staging/integration testing.
3. **Stateless Rate Limiting:** Per-IP in-memory rate limiting (`429`) from Java's single-JVM `RateLimiter` is not implemented in stateless Deno isolates.

---

## 9. Exact Commands for Local Testing

```powershell
& "$env:USERPROFILE\.deno\bin\deno.exe" check "supabase\functions\medfinder-api\index.ts"
& "$env:USERPROFILE\.deno\bin\deno.exe" test "supabase\functions\medfinder-api\index.test.ts"
```

---

## 10. Remaining Blockers

- None for proceeding to M2 Step 3 (controlled deployment & live PostgREST/PBKDF2 integration testing), pending explicit user approval.
