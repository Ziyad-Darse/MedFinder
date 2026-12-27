# MedFinder — Stage M2 Step 1: Supabase Edge Function Compatibility Audit

**Date:** 2026-12-22
**Mode:** Read-Only Architecture & Compatibility Audit
**Scope:** Java REST Backend (`com.medfinder.*`), Deployed Supabase PostgreSQL 17.12 RPC/RLS Layer (M1), and React Native Mobile Client (`mobile/src/services/*`)
**Target Edge Function:** `medfinder-api` (not yet implemented or deployed)

---

## 1. Existing Java API Endpoint Inventory (23 Routes)

All 22 functional areas requested (plus `POST /api/medicines/catalog` present in `InventoryController.java`) are documented below. All routes support `OPTIONS` preflight returning `204 No Content`. Unsupported HTTP methods return `405 Method Not Allowed`.

| # | Method & Path | Auth | Role | Request Body / Query Params | Response Structure & Status | DB Operations | Validation & Authorization | Error Responses | Classification |
|---:|---|---|---|---|---|---|---|---|---|
| 1 | `GET /api/health` | None | Public | None | `200`: `{status:"UP", service:"MedFinder API", timestamp}` | None | Method must be `GET` | `405` | **READY TO IMPLEMENT** |
| 2 | `POST /api/auth/register/customer` | None (Rate-limited) | Public | JSON: `{username, email, password, phoneNumber, address}` | `201`: `AuthResponse` `{token, expiresInSeconds, user: UserDto}` | Calls `rpc_register_customer` | Username `<=50`, valid email `<=254`, password `8..128`, phone `<=20`, address `<=255` | `400` validation, `409` duplicate (`23505`), `429` rate limit | **REQUIRES ADAPTER** (hash password in Deno, call RPC, wrap in `AuthResponse` + sign token) |
| 3 | `POST /api/auth/register/pharmacy` | None (Rate-limited) | Public | JSON: `{username, loginEmail, password, pharmacyName, address, phoneNumber, contactEmail, openingHours}` | `201`: `AuthResponse` `{token, expiresInSeconds, user: UserDto}` | Calls `rpc_register_pharmacy` | Username `<=50`, emails `<=254`, password `8..128`, pharmacyName `<=120`, address `<=255`, phone `<=20`, hours `<=100` | `400` validation, `409` duplicate (`23505`), `429` rate limit | **REQUIRES ADAPTER** (hash password in Deno, call RPC, wrap in `AuthResponse` + sign token) |
| 4 | `POST /api/auth/login` | None (Rate-limited) | Public | JSON: `{usernameOrEmail, password}` | `200`: `AuthResponse` `{token, expiresInSeconds, user: UserDto}` | `SELECT` `users` (`LOWER(username)=LOWER(?) OR LOWER(email)=LOWER(?)`) via `service_role` | Non-blank identifier `<=254`, password `<=128`; **block `is_prototype = TRUE`**; verify PBKDF2 hash | `400` missing/oversized, `401` invalid creds or prototype account, `403` unsupported role, `429` | **READY TO IMPLEMENT** (direct `service_role` query + Deno PBKDF2 verify + HMAC token sign) |
| 5 | `GET /api/medicines/search` | None | Public | Query: `name` (req, `<=100`) | `200`: `MedicineSearchResultDto[]` | `SELECT` `inventory` JOIN `medicines` JOIN `pharmacies` via `service_role` | Non-blank `name <= 100` | `400` missing/blank/oversized | **READY TO IMPLEMENT** |
| 6 | `GET /api/medicines/category` | None | Public | Query: `category` (req, `<=100`) | `200`: `MedicineSearchResultDto[]` | `SELECT` `inventory` JOIN `medicines` JOIN `pharmacies` via `service_role` | Non-blank `category <= 100` | `400` missing/blank/oversized | **READY TO IMPLEMENT** |
| 7 | `GET /api/medicines/available` | None | Public | Query: `name` (req, `<=100`) | `200`: `MedicineSearchResultDto[]` | `SELECT` `inventory` (`quantity_available > 0`) JOIN `medicines` JOIN `pharmacies` | Non-blank `name <= 100` | `400` missing/blank/oversized | **READY TO IMPLEMENT** |
| 8 | `GET /api/medicines/compare` | None | Public | Query: `name` (req, `<=100`) | `200`: `MedicineSearchResultDto[]` (price ASC) | `SELECT` `inventory` JOIN `medicines` JOIN `pharmacies` ordered by `price ASC` | Non-blank `name <= 100` | `400` missing/blank/oversized | **READY TO IMPLEMENT** |
| 9 | `GET /api/medicines/nearby` | None | Public | Query: `name` (`<=100`) AND (`lat` `[-90,90]` + `lon` `[-180,180]` + opt `radiusKm > 0`) OR `address` (`<=255`) | `200`: `MedicineSearchResultDto[]` | `lat/lon` mode: `rpc_search_nearby_medicines`; `address` mode: `service_role` query | Finite `lat/lon`, positive `radiusKm`, or non-blank `address <= 255` | `400` invalid coords/radius/params | **REQUIRES ADAPTER** (map snake_case RPC rows to camelCase DTO + `available` boolean; keep `address` fallback) |
| 10a | `GET /api/medicines/catalog` | None | Public | Query: `name` (req, `<=100`) | `200`: `MedicineDto[]` | `SELECT` `medicines` via `service_role` | Non-blank `name <= 100` | `400` missing/blank/oversized | **READY TO IMPLEMENT** |
| 10b | `POST /api/medicines/catalog` | Bearer | `PHARMACY` | JSON: `{medicineName, description, category, manufacturer}` | `201`: `MedicineDto` | `INSERT` into `medicines` via `service_role` | `PHARMACY` role + owned pharmacy check; `medicineName` req `<=150`, optional fields bounded | `400`, `401`, `403` | **READY TO IMPLEMENT** |
| 11 | `POST /api/reservations` | Bearer | `CUSTOMER` | JSON: `{pharmacyId, items: [{medicineId, quantity}]}` | `201`: `ReservationResponse` | Calls `rpc_create_reservation` | `CUSTOMER` role; `1..50` items; positive IDs/qty; overflow check | `400` invalid/unstocked (`22023`), `401`, `403`, `404` missing pharmacy (`P0002`) | **REQUIRES ADAPTER** (map `P0002` on pharmacy to `404`, `22023` to `400`) |
| 12 | `GET /api/reservations/customer` | Bearer | `CUSTOMER` | None | `200`: `ReservationResponse[]` | `SELECT` `reservations` + `reservation_items` for `auth.userId` | `CUSTOMER` role | `401`, `403` | **READY TO IMPLEMENT** |
| 13 | `GET /api/reservations/{id}` | Bearer | `CUSTOMER` or `PHARMACY` | Path: `{id}` (`>0`) | `200`: `ReservationResponse` | `SELECT` `reservations` + `reservation_items` | Owner customer (`customer_id == auth.userId`) OR owner pharmacy (`pharmacy_id == ownedPharmacyId`) | `400`, `401`, `403`, `404` | **READY TO IMPLEMENT** |
| 14 | `PATCH /api/reservations/{id}/cancel` | Bearer | `CUSTOMER` | Path: `{id}` (`>0`) | `200`: `ReservationResponse` | Calls `rpc_cancel_reservation` | `CUSTOMER` role; owns reservation; status `PENDING` | `400`, `401`, `403` (`42501`), `404` (`P0002`), `409` (`P0001`) | **READY TO IMPLEMENT** |
| 15 | `GET /api/reservations/pharmacy` | Bearer | `PHARMACY` | Query: optional `status` (`PENDING\|APPROVED\|REJECTED\|CANCELLED`) | `200`: `ReservationResponse[]` | `SELECT` `pharmacies` (by `user_id`) + `reservations` + `reservation_items` | `PHARMACY` role; valid `status` enum if provided | `400`, `401`, `403` | **READY TO IMPLEMENT** |
| 16 | `PATCH /api/reservations/{id}/approve` | Bearer | `PHARMACY` | Path: `{id}` (`>0`) | `200`: `ReservationResponse` | Calls `rpc_approve_reservation` | `PHARMACY` role; owns reservation; status `PENDING`; sufficient stock | `400`, `401`, `403` (`42501`), `404` (`P0002`), `409` (`P0001`) | **READY TO IMPLEMENT** |
| 17 | `PATCH /api/reservations/{id}/reject` | Bearer | `PHARMACY` | Path: `{id}` (`>0`) | `200`: `ReservationResponse` | Calls `rpc_reject_reservation` | `PHARMACY` role; owns reservation; status `PENDING` | `400`, `401`, `403` (`42501`), `404` (`P0002`), `409` (`P0001`) | **READY TO IMPLEMENT** |
| 18 | `GET /api/pharmacy/inventory` | Bearer | `PHARMACY` | None | `200`: `InventoryItemDto[]` | `SELECT` `inventory` JOIN `medicines` for owned `pharmacy_id` | `PHARMACY` role + owned pharmacy check | `401`, `403` | **READY TO IMPLEMENT** |
| 19 | `POST /api/pharmacy/inventory` | Bearer | `PHARMACY` | JSON: `{medicineId, price, quantityAvailable}` | `201`: `InventoryItemDto` | `INSERT` into `inventory` via `service_role` + hydrated `SELECT` | `PHARMACY` role; `price` in `[0, 99999999.99]`; `quantityAvailable >= 0`; medicine exists | `400`, `401`, `403`, `404` missing medicine, `409` already exists (`23505`) | **READY TO IMPLEMENT** |
| 20 | `PATCH /api/pharmacy/inventory/{medicineId}/price` | Bearer | `PHARMACY` | Path: `{medicineId}`; JSON: `{price}` | `200`: `InventoryItemDto` | `UPDATE` `inventory.price` + hydrated `SELECT` | `PHARMACY` role; valid `price` | `400`, `401`, `403`, `404` item not found | **READY TO IMPLEMENT** |
| 21 | `PATCH /api/pharmacy/inventory/{medicineId}/stock` | Bearer | `PHARMACY` | Path: `{medicineId}`; JSON: `{quantityAvailable}` | `200`: `InventoryItemDto` | `UPDATE` `inventory.quantity_available` + hydrated `SELECT` | `PHARMACY` role; `quantityAvailable >= 0` | `400`, `401`, `403`, `404` item not found | **READY TO IMPLEMENT** |
| 22 | `DELETE /api/pharmacy/inventory/{medicineId}` | Bearer | `PHARMACY` | Path: `{medicineId}` | `200`: `{deleted:true, pharmacyId, medicineId}` | `DELETE` from `inventory` | `PHARMACY` role + owned pharmacy check | `400`, `401`, `403`, `404` item not found | **READY TO IMPLEMENT** |

---

## 2. Authentication Compatibility Findings

### 2.1 Password Hashing (`PasswordUtil.java`)
- **Algorithm:** `PBKDF2WithHmacSHA256`
- **Iterations:** `120,000`
- **Salt:** `16` random bytes (`128` bits), standard Base64 encoded (`Base64.getEncoder()`).
- **Derived Key:** `256` bits (`32` bytes), standard Base64 encoded.
- **Storage Format:** `pbkdf2_sha256$<iterations>$<base64Salt>$<base64Hash>`
- **Deno Web Crypto Parity:** Fully reproducible in Deno using `crypto.subtle.importKey('raw', utf8(password), 'PBKDF2', false, ['deriveBits'])` and `crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations }, key, expectedHashBytes.length * 8)`, followed by constant-time byte comparison. Existing hashes in `public.users` (including genuine CUSTOMER accounts with individual IDs omitted) will verify identically.

### 2.2 Login & Uniqueness (`AuthService.java`, `UserRepository.java`)
- **Identifier Lookup:** Case-insensitive match against either `username` or `email` (`LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?)`).
- **Prototype Account Block:** If `is_prototype = TRUE`, `UserRepository.authenticate` unconditionally returns `null`, which `AuthController` maps to `401 Invalid credentials.`. `medfinder-api` must enforce this same check before password verification.
- **Case-Insensitive Uniqueness:** Enforced by database unique indexes; duplicate inserts raise SQLSTATE `23505`, mapped to HTTP `409 Conflict`.

### 2.3 Bearer Token Signing & Verification (`TokenService.java`)
- **Format:** `<base64urlNoPad(payload)>.<base64urlNoPad(signature)>`
- **Payload String:** `${userId}:${ROLE}:${issuedAtEpochSec}:${expiresAtEpochSec}` (UTF-8 encoded, then Base64URL without padding).
- **Signature:** `HMAC-SHA256` over the ASCII bytes of `<base64urlNoPad(payload)>` using `API_TOKEN_SECRET` (minimum `32` bytes), encoded as Base64URL without padding.
- **Expiration & Claims:** Default TTL `3600` seconds; rejects `issuedAt > now + 30s`, `now >= expiresAt`, `userId <= 0`, or role not in `CUSTOMER | PHARMACY`.
- **Deno Web Crypto Parity:** Fully reproducible via `crypto.subtle.importKey('raw', secretBytes, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign', 'verify'])`. Setting the same `API_TOKEN_SECRET` secret in Supabase Edge Function Secrets preserves token compatibility across Java and Edge Functions.

---

## 3. Live PostgreSQL RPC Signature & Behavior Mapping

All 7 RPCs are live in `public` with `SECURITY DEFINER`, `search_path = pg_catalog, public, pg_temp`, and `EXECUTE` restricted to `postgres` and `service_role`:

1. **`rpc_register_customer(p_username text, p_email text, p_password_hash text, p_phone_number text, p_address text)`**
   - Returns `TABLE(user_id, username, email, role, phone_number, address)`.
   - Errors: `22023` (invalid params / hash prefix), `23505` (duplicate username/email).
   - *Adapter note:* Edge Function hashes password first, calls RPC, and wraps output into `AuthResponse`.
2. **`rpc_register_pharmacy(p_username text, p_login_email text, p_password_hash text, p_pharmacy_name text, p_address text, p_phone_number text, p_contact_email text, p_opening_hours text)`**
   - Returns `TABLE(user_id, username, email, role, pharmacy_id, pharmacy_name)`.
   - Errors: `22023`, `23505`.
   - *Adapter note:* Edge Function hashes password first, calls RPC, and wraps output into `AuthResponse`.
3. **`rpc_create_reservation(p_customer_id integer, p_pharmacy_id integer, p_items jsonb)`**
   - Returns `JSONB` matching `ReservationResponse` (`reservationId`, `customerId`, `pharmacyId`, `status`, `createdAt`, `updatedAt`, `items`).
   - Merges duplicate `medicineId`s, snapshots `inventory.price`, rejects overflow `> 2147483647`.
   - Errors: `22023` (invalid inputs/overflow/unstocked medicine), `P0002` (customer or pharmacy not found).
   - *Adapter note:* Map `P0002` to `404` when pharmacy not found (matching `ReservationController`), `22023` to `400`.
4. **`rpc_approve_reservation(p_reservation_id integer, p_owner_user_id integer)`**
   - Returns `JSONB` (`ReservationResponse`). Locks reservation + inventory `FOR UPDATE` ordered by `medicine_id ASC`.
   - Errors: `42501` (`403`), `P0002` (`404`), `P0001` (`409` insufficient stock / missing inventory / non-`PENDING`).
5. **`rpc_reject_reservation(p_reservation_id integer, p_owner_user_id integer)`**
   - Returns `JSONB` (`ReservationResponse`). Errors: `42501` (`403`), `P0002` (`404`), `P0001` (`409`).
6. **`rpc_cancel_reservation(p_reservation_id integer, p_customer_id integer)`**
   - Returns `JSONB` (`ReservationResponse`). Errors: `42501` (`403`), `P0002` (`404`), `P0001` (`409`).
7. **`rpc_search_nearby_medicines(p_medicine_name text, p_latitude double precision, p_longitude double precision, p_radius_km double precision DEFAULT NULL)`**
   - Returns `TABLE` in snake_case (`medicine_id`, ..., `available_quantity`, `distance_km`, `is_prototype`, `is_estimated`).
   - Errors: `22023` (`400` invalid coords/radius). Uses `STRPOS` (safe against `%`/`_` wildcards).
   - *Adapter note:* Edge Function maps snake_case rows to camelCase `MedicineSearchResultDto` and computes `available: row.available_quantity > 0`.

**Direct-Table Queries via `service_role`:** Because `service_role` has `rolbypassrls = true` and retains `SELECT`/`INSERT`/`UPDATE`/`DELETE` on all 7 tables, read-only search/catalog/list endpoints and inventory CRUD can query PostgREST directly using `SUPABASE_SERVICE_ROLE_KEY` inside the Edge Function without weakening `anon`/`authenticated` RLS.

---

## 4. Proposed `medfinder-api` Edge Function Architecture

```
Android APK ──HTTPS──▶ Supabase Edge Function (medfinder-api, verify_jwt=false)
                            │
                            ├── Public Routes (/health, /auth/*, /medicines/search|category|available|compare|nearby|catalog)
                            ├── Protected Routes (verify custom HMAC Bearer token + CUSTOMER/PHARMACY role)
                            │
                            ▼ (SUPABASE_SERVICE_ROLE_KEY, server-side only)
                       PostgREST / PostgreSQL RPCs (rpc_*) & Parameterized Table Queries
                            │
                            ▼
                       Live Supabase PostgreSQL 17.12 (RLS enabled on all 7 tables)
```

- **JWT Verification Setting:** Deploy `medfinder-api` with `verify_jwt = false` (`--no-verify-jwt`). Supabase's built-in gateway JWT check expects Supabase Auth JWTs and rejects both unauthenticated public routes and MedFinder's custom 2-part HMAC tokens (`userId:ROLE:iat:exp`). `medfinder-api` performs its own Bearer token verification on protected routes.
- **Request/Response Parity:** Enforce `64 KB` max body (`413`), return `ErrorResponse` (`{status, error, message, timestamp}`), set `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control: no-store`, and CORS headers (`Allow-Methods: GET, POST, PATCH, DELETE, OPTIONS`, `Allow-Headers: Content-Type, Authorization`).

---

## 5. Mobile Compatibility Assessment

- [apiConfig.ts](file:///c:/Users/ZIYAD/Desktop/MedFinder/mobile/src/services/apiConfig.ts) and [apiClient.ts](file:///c:/Users/ZIYAD/Desktop/MedFinder/mobile/src/services/apiClient.ts) use `${API_BASE_URL}${path}` with `fetch`, `Accept: application/json`, `Content-Type: application/json`, and `Authorization: Bearer <token>`.
- No `apikey` header is sent by the mobile app; with `verify_jwt = false` on `medfinder-api`, **the mobile app requires only updating `API_BASE_URL`** to `https://<project-ref>.supabase.co/functions/v1/medfinder-api` (once M2 deployment & verification complete).

---

## 6. Security Considerations & Identified Risks

1. **PBKDF2 Cross-Runtime Parity:** Must verify Deno `crypto.subtle` PBKDF2 (`120,000` iterations, `SHA-256`) produces identical output to Java `PasswordUtil` on existing hashes before cutover.
2. **HMAC Token Secret & Clock Skew:** `API_TOKEN_SECRET` (`>= 32` bytes) must be stored in Supabase Edge Function Secrets and never exposed in responses or logs.
3. **Prototype Account Isolation:** `POST /api/auth/login` must unconditionally reject `is_prototype = TRUE` with `401` before password verification.
4. **PostgREST RPC Calling & Response Unwrapping:** `rpc_create/approve/reject/cancel_reservation` return scalar `JSONB`, whereas `rpc_register_*` and `rpc_search_nearby_medicines` return table rows (`JSON` arrays). Client calls must handle both shapes cleanly.
5. **PostgreSQL SQLSTATE-to-HTTP Mapping:** PostgREST surfaces `err.code` (`22023` -> `400`, `23505` -> `409`, `42501` -> `403`, `P0002` -> `404`, `P0001` -> `409`). Any unmapped DB error must return generic `500` without leaking SQL details.
6. **Service-Role Key Exposure:** `SUPABASE_SERVICE_ROLE_KEY` must only live in Edge Function Secrets; never return it or include it in mobile bundles.
7. **Nearby Search Coordinate & Address Fallback:** `GET /api/medicines/nearby` supports both `lat/lon/radiusKm` (via `rpc_search_nearby_medicines`) and `address` (via parameterized PostgREST query). Both modes must be preserved, and `STRPOS`/parameterized `ilike` escaping must prevent wildcard injection.
8. **CORS & Mobile HTTPS:** `OPTIONS` must return `204` with `Access-Control-Allow-Origin` and `Authorization, Content-Type` allowed headers.
9. **Edge Function Execution Limits & Rate Limiting:** Deno Edge Functions have stateless isolates (in-memory rate limiters do not persist across isolates, unlike Java's single-JVM `RateLimiter`); per-isolate or DB/KV-backed rate limiting should be evaluated if strict brute-force protection is required.
10. **Mobile Base URL Cutover:** Updating `PRODUCTION_API_URL` / `EXPO_PUBLIC_API_URL` in mobile must wait until `medfinder-api` passes end-to-end staging/production smoke tests.

---

## 7. Recommended Implementation Sequence & Expected Files

1. **M2 Step 2:** Scaffold `supabase/config.toml` (`verify_jwt = false` for `medfinder-api`) and `supabase/functions/medfinder-api/index.ts` (plus modular helpers `auth.ts`, `db.ts`, `routes/*.ts`) with Deno unit tests for PBKDF2, HMAC tokens, and DTO mapping.
2. **M2 Step 3:** Deploy `medfinder-api` to Supabase (`supabase functions deploy medfinder-api --no-verify-jwt`) and configure `API_TOKEN_SECRET` secret.
3. **M2 Step 4:** Run read-only + synthetic isolated integration tests against `medfinder-api` (verifying PBKDF2 parity, prototype block, RLS enforcement, reservation concurrency, and nearby search).
4. **M2 Step 5:** Update `mobile/src/services/apiConfig.ts` (`PRODUCTION_API_URL`) and verify mobile build before retiring Render.

**Expected Files in Later Stages:**
- `supabase/config.toml`
- `supabase/functions/medfinder-api/index.ts`
- `supabase/functions/medfinder-api/auth.ts`
- `supabase/functions/medfinder-api/db.ts`
- `supabase/functions/medfinder-api/errors.ts`
- `mobile/src/services/apiConfig.ts` (cutover stage only)
