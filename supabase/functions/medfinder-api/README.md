# MedFinder Supabase Edge Function (`medfinder-api`)

This Deno-based Supabase Edge Function exposes the REST API consumed by the MedFinder mobile application. It enforces stateless HMAC token authentication, role-based authorization (`CUSTOMER` / `PHARMACY`), strict input validation, request-size limits (64 KB streamed byte cap), and atomic PostgreSQL RPC delegation.

## Local Testing (Offline, Mocked)

The test suite uses mock `DbClient` implementations and an intercepted `globalThis.fetch` for PostgREST URL checks. No network access, environment variables, or production Supabase credentials are required.

```bash
deno test supabase/functions/medfinder-api/index.test.ts
```

## Required Environment Variable Names (Deployment Only)

Never commit values or `.env` files to the repository.

| Variable | Purpose |
| :--- | :--- |
| `SUPABASE_URL` | Project REST API base URL. |
| `SUPABASE_SERVICE_ROLE_KEY` | Server-side key used exclusively inside the Edge Function to call PostgREST and RPC functions. |
| `API_TOKEN_SECRET` | Random secret (`>= 32` bytes) used to sign and verify bearer tokens. |
| `API_TOKEN_TTL_SECONDS` | Optional token lifetime in seconds (default: `3600`). |
| `API_ALLOWED_ORIGINS` | Optional comma-separated CORS allowlist (defaults to `*` if unset). |

## API Route Map (23 Endpoints)

### Health & Authentication
| Method | Path | Auth | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/health` | Public | Service health check. |
| `POST` | `/api/auth/register/customer` | Public | Calls `rpc_register_customer`. |
| `POST` | `/api/auth/register/pharmacy` | Public | Calls `rpc_register_pharmacy`. |
| `POST` | `/api/auth/login` | Public | Blocks `is_prototype = true` accounts; PBKDF2 password verification. |

### Medicine Search & Catalog
| Method | Path | Auth | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/medicines/search?name=` | Public | Case-insensitive search sorted by price. |
| `GET` | `/api/medicines/category?category=` | Public | Filter by medicine category. |
| `GET` | `/api/medicines/available?name=` | Public | In-stock only search. |
| `GET` | `/api/medicines/compare?name=` | Public | Exact/normalized price comparison across pharmacies. |
| `GET` | `/api/medicines/nearby?name=&lat=&lon=&radiusKm=` | Public | Calls `rpc_search_nearby_medicines`; falls back to `?name=&address=` when coordinates are omitted. |
| `GET` | `/api/medicines/catalog?name=` | Public | Searches shared `medicines` catalog. |
| `POST` | `/api/medicines/catalog` | `PHARMACY` | Adds a medicine to the shared catalog. |

### Reservations
| Method | Path | Auth | Notes |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/reservations` | `CUSTOMER` | Calls `rpc_create_reservation`; ignores client-supplied `customerId`. |
| `GET` | `/api/reservations/customer` | `CUSTOMER` | Lists caller's reservations. |
| `GET` | `/api/reservations/pharmacy?status=` | `PHARMACY` | Lists owned pharmacy's reservations (optional status filter). |
| `GET` | `/api/reservations/{id}` | Owner | Accessible only by owning customer or owning pharmacy. |
| `PATCH` | `/api/reservations/{id}/approve` | `PHARMACY` | Calls `rpc_approve_reservation` (atomic lock + stock deduction). |
| `PATCH` | `/api/reservations/{id}/reject` | `PHARMACY` | Calls `rpc_reject_reservation`. |
| `PATCH` | `/api/reservations/{id}/cancel` | `CUSTOMER` | Calls `rpc_cancel_reservation`. |

### Pharmacy Inventory
| Method | Path | Auth | Notes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/pharmacy/inventory` | `PHARMACY` | Lists owned pharmacy inventory. |
| `POST` | `/api/pharmacy/inventory` | `PHARMACY` | Validates medicine existence, non-negative price, non-negative integer stock. |
| `PATCH` | `/api/pharmacy/inventory/{medicineId}/price` | `PHARMACY` | Updates price scoped to owned `pharmacy_id`. |
| `PATCH` | `/api/pharmacy/inventory/{medicineId}/stock` | `PHARMACY` | Updates quantity scoped to owned `pharmacy_id`. |
| `DELETE` | `/api/pharmacy/inventory/{medicineId}` | `PHARMACY` | Removes item scoped to owned `pharmacy_id`. |

## Security Notes
- PostgREST filter values are strictly escaped/quoted so user input cannot inject additional filter clauses.
- `PgError` codes are translated cleanly: `22023` → `400`, `23505` → `409`, `42501` → `403`, `P0002` → `404`, `P0001` → `409`, unknown → generic `500`.
- When `API_ALLOWED_ORIGINS` is configured as an allowlist, only exact matching origins receive `Access-Control-Allow-Origin` and `Vary: Origin`.
