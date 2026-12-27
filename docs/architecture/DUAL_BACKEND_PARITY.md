# MedFinder Dual-Backend Parity Reference

MedFinder maintains **two backend runtimes** against the same **PostgreSQL 17** schema (`docs/database-design/schema.sql`) and **23-route REST contract**:

1. **Hosted Mobile Backend (`supabase/functions/medfinder-api/`, Deno / TypeScript)** — Used by EAS `preview` and `production` Android builds. Calls PostgREST and `service_role`-only PostgreSQL RPC functions (`rpc_*`).
2. **Local / OOP Coursework Backend (`src/com/medfinder/`, Core Java 25 `HttpServer`)** — Used for local development, isolated testing, CS2010 OOP evaluation, and local Android demo mode (`docs/demo/LOCAL_ANDROID_DEMO.md`). Calls PostgreSQL over JDBC with explicit transactions (`SELECT ... FOR UPDATE`).

> **Important:** The hosted mobile app does **not** route requests through the Java server. Both backends enforce independent authentication, validation, and role/ownership checks against the same database schema.

## Route Parity Matrix

| # | Method & Path | Java `ApiServer` | Supabase Edge Function | Auth |
|---:| :--- | :--- | :--- | :--- |
| 1 | `GET /api/health` | `ApiServer` health handler | `router.ts` health handler | Public |
| 2 | `POST /api/auth/register/customer` | `AuthController` → `AuthService` | `rpc_register_customer` | Public |
| 3 | `POST /api/auth/register/pharmacy` | `AuthController` → `AuthService` | `rpc_register_pharmacy` | Public |
| 4 | `POST /api/auth/login` | `AuthController` + `RateLimiter` | `router.ts` + PBKDF2 verify | Public |
| 5 | `GET /api/medicines/search?name=` | `SearchController` | PostgREST query (`imatch`) | Public |
| 6 | `GET /api/medicines/category?category=` | `SearchController` | PostgREST query | Public |
| 7 | `GET /api/medicines/available?name=` | `SearchController` | PostgREST query (`qty > 0`) | Public |
| 8 | `GET /api/medicines/compare?name=` | `SearchController` | PostgREST query | Public |
| 9 | `GET /api/medicines/nearby` | `SearchController` + Haversine | `rpc_search_nearby_medicines` / address fallback | Public |
| 10 | `GET /api/medicines/catalog?name=` | `InventoryController` | PostgREST query | Public |
| 11 | `POST /api/medicines/catalog` | `InventoryController` | PostgREST insert | `PHARMACY` |
| 12 | `POST /api/reservations` | `ReservationController` | `rpc_create_reservation` | `CUSTOMER` |
| 13 | `GET /api/reservations/customer` | `ReservationController` | PostgREST query | `CUSTOMER` |
| 14 | `GET /api/reservations/pharmacy?status=` | `ReservationController` | PostgREST query | `PHARMACY` |
| 15 | `GET /api/reservations/{id}` | `ReservationController` | PostgREST query + owner check | Owner |
| 16 | `PATCH /api/reservations/{id}/approve` | `ReservationController` (`FOR UPDATE`) | `rpc_approve_reservation` | `PHARMACY` |
| 17 | `PATCH /api/reservations/{id}/reject` | `ReservationController` | `rpc_reject_reservation` | `PHARMACY` |
| 18 | `PATCH /api/reservations/{id}/cancel` | `ReservationController` | `rpc_cancel_reservation` | `CUSTOMER` |
| 19 | `GET /api/pharmacy/inventory` | `InventoryController` | PostgREST query | `PHARMACY` |
| 20 | `POST /api/pharmacy/inventory` | `InventoryController` | PostgREST insert | `PHARMACY` |
| 21 | `PATCH /api/pharmacy/inventory/{id}/price` | `InventoryController` | PostgREST update (owner-scoped) | `PHARMACY` |
| 22 | `PATCH /api/pharmacy/inventory/{id}/stock` | `InventoryController` | PostgREST update (owner-scoped) | `PHARMACY` |
| 23 | `DELETE /api/pharmacy/inventory/{id}` | `InventoryController` | PostgREST delete (owner-scoped) | `PHARMACY` |

## Known Architectural Differences

| Aspect | Java `ApiServer` | Supabase Edge Function (`medfinder-api`) |
| :--- | :--- | :--- |
| Rate limiting (`429`) | In-JVM `RateLimiter` on auth endpoints | Not enforced cross-isolate (stateless Deno isolates) |
| Database concurrency | Explicit JDBC `conn.setAutoCommit(false)` + `FOR UPDATE` | Atomic PostgreSQL `rpc_*` functions |
| CORS | Configurable allowlist | `API_ALLOWED_ORIGINS` allowlist with `Vary: Origin` (defaults to `*` if unset) |
| Compiler / Runtime | `pom.xml` targets Java 25 (JDK 22 verified locally via override) | Deno / TypeScript on Supabase Edge Runtime |
| Mobile `apiClient.ts` timeout | 60 s `AbortController` timeout | 60 s `AbortController` timeout (accommodates cold starts) |
