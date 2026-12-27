# MedFinder REST API Documentation

## 1. API Overview

The **MedFinder REST API** is a Java 25 backend service built with the JDK's built-in `com.sun.net.httpserver.HttpServer` and **Gson 2.11.0**, connected to a **Supabase PostgreSQL 17** database over SSL via JDBC.

### Layered Architecture

```mermaid
flowchart LR
    Mobile["Mobile App (Android / iOS)"] -->|HTTP / JSON| Server["ApiServer (JDK HttpServer)"]
    Server --> Controllers["Controllers (Auth, Search, Reservation)"]
    Controllers -->|DTOs & AuthContext| Services["Services (AuthService, SearchService, ReservationService)"]
    Services --> Repos["JDBC Repositories"]
    Repos -->|PreparedStatement + SSL| DB[("Supabase PostgreSQL 17")]
```

- **Controllers (`com.medfinder.controller`):** Parse HTTP requests, enforce bearer-token authentication and role/ownership rules, map exceptions to HTTP status codes, and return JSON DTOs.
- **DTOs (`com.medfinder.dto`):** Define the exact JSON request and response contracts so internal models, passwords, and hashes are never exposed.
- **Services (`com.medfinder.service`):** Coordinate business validation and repository workflows.
- **Repositories (`com.medfinder.repository`):** Execute parameterized SQL queries, manage atomic transactions, and perform row-level locking (`SELECT ... FOR UPDATE`).

---

## 2. Base URL and Configuration

- **Local Development Base URL:** `http://127.0.0.1:8080`
- **Server Configuration Variables** (loaded from environment variables or a local `.env` file):
  - `API_HOST` — Bind host (default: `127.0.0.1`)
  - `API_PORT` — Bind port (default: `8080`, valid range `1`–`65535`)
  - `API_TOKEN_SECRET` — Required signing secret (minimum `32` bytes)
  - `API_TOKEN_TTL_SECONDS` — Token lifetime in seconds (default: `3600`)
  - `API_ALLOWED_ORIGINS` — Comma-separated browser origins allowed by CORS (default: `*` for local development; set explicit origins such as `https://app.example.com` in production)
  - `API_LOGIN_RATE_LIMIT` — Max `POST /api/auth/login` requests per client IP per window (default: `5`, must be `> 0`)
  - `API_LOGIN_RATE_WINDOW_SECONDS` — Login rate-limit window in seconds (default: `900` = 15 minutes, must be `> 0`)
  - `API_REGISTRATION_RATE_LIMIT` — Max registration requests per client IP per window per registration route (default: `5`, must be `> 0`)
  - `API_REGISTRATION_RATE_WINDOW_SECONDS` — Registration rate-limit window in seconds (default: `900` = 15 minutes, must be `> 0`)
  - `API_THREAD_POOL_SIZE` — Fixed worker thread count for `ApiServer` (default: `10`, must be `> 0`)
  - `API_MAX_QUEUED_REQUESTS` — Bounded `ArrayBlockingQueue` capacity for pending HTTP tasks (default: `100`, must be `> 0`)
  - `API_SHUTDOWN_GRACE_SECONDS` — Graceful shutdown wait period for HTTP server & executor (default: `10`, must be `>= 0`)
  - `DB_CONNECT_TIMEOUT_SECONDS` — PostgreSQL JDBC TCP connect timeout in seconds (default: `15`, must be `> 0`)
  - `DB_SOCKET_TIMEOUT_SECONDS` — PostgreSQL JDBC socket read timeout in seconds (default: `30`, must be `> 0`)
- **Production HTTPS Requirement:** The built-in JDK `HttpServer` serves plain HTTP only. For remote mobile access in production, deploy the server behind a TLS-terminating reverse proxy (e.g., Nginx, Caddy) or hosting platform that provides **HTTPS**.

---

## 3. Authentication

MedFinder uses **HMAC-SHA256 bearer-token authentication**.

1. A client registers (`POST /api/auth/register/customer` or `POST /api/auth/register/pharmacy`) or logs in (`POST /api/auth/login`).
2. Registration automatically authenticates the new account and returns an `AuthResponse` containing a signed `token`, `expiresInSeconds`, and a safe `user` object (`UserDto`).
3. For protected endpoints, the client sends the token in the `Authorization` header:
   ```text
   Authorization: Bearer <token>
   ```
4. **Supported Roles:** `CUSTOMER` and `PHARMACY`.
5. **Token Validation Rules (`TokenService`):**
   - Tokens expire after `API_TOKEN_TTL_SECONDS` (default `3600` seconds).
   - Missing, malformed, tampered, expired, future-issued (beyond 30s clock skew), or unsupported-role tokens are rejected with `401 Unauthorized`.
6. **Public vs. Protected Endpoints:**
   - **Public:** `GET /api/health`, all `/api/auth/*` endpoints, and all `/api/medicines/*` endpoints.
   - **Protected (Bearer token required):** All `/api/reservations*` endpoints.

---

## 4. Endpoint Reference

### Health

#### `GET /api/health`
- **Purpose:** Verify the API server is running.
- **Authentication:** Public.
- **Example Response (`200 OK`):**
  ```json
  {
    "status": "UP",
    "service": "MedFinder API",
    "timestamp": "2026-12-15T10:30:00.123456Z"
  }
  ```
- **Possible Status Codes:** `200`, `204` (`OPTIONS`), `405` (non-`GET`).

---

### Authentication

#### `POST /api/auth/register/customer`
- **Purpose:** Register a new customer account and issue an authentication token.
- **Authentication:** Public.
- **Request Body (`CustomerRegisterRequest`):**
  ```json
  {
    "username": "abebe_bikila",
    "email": "abebe@example.com",
    "password": "StrongPassword#2026",
    "phoneNumber": "+251-91-555-0100",
    "address": "Bole Subcity, Addis Ababa"
  }
  ```
- **Success Response (`201 Created` — `AuthResponse`):**
  ```json
  {
    "token": "<bearer-token>",
    "expiresInSeconds": 3600,
    "user": {
      "userId": 1,
      "username": "abebe_bikila",
      "email": "abebe@example.com",
      "role": "CUSTOMER"
    }
  }
  ```
- **Possible Status Codes:** `201`, `400` (validation error, weak password `< 8` chars, malformed JSON/empty body), `405`, `409` (duplicate username or email), `413` (body > 64 KB), `500`.

#### `POST /api/auth/register/pharmacy`
- **Purpose:** Register a new pharmacy owner account and pharmacy profile, and issue an authentication token.
- **Authentication:** Public.
- **Request Body (`PharmacyRegisterRequest`):**
  ```json
  {
    "username": "citycare_admin",
    "loginEmail": "owner@citycare.example.com",
    "password": "PharmacyPass#2026",
    "pharmacyName": "City Care Pharmacy",
    "address": "12 Bole Road, Addis Ababa",
    "phoneNumber": "+251-11-555-0101",
    "contactEmail": "contact@citycare.example.com",
    "openingHours": "08:00 - 22:00"
  }
  ```
- **Success Response (`201 Created` — `AuthResponse`):**
  ```json
  {
    "token": "<bearer-token>",
    "expiresInSeconds": 3600,
    "user": {
      "userId": 2,
      "username": "citycare_admin",
      "email": "owner@citycare.example.com",
      "role": "PHARMACY"
    }
  }
  ```
- **Possible Status Codes:** `201`, `400`, `405`, `409`, `413`, `500`.

#### `POST /api/auth/login`
- **Purpose:** Authenticate an existing `CUSTOMER` or `PHARMACY` user by username or email.
- **Authentication:** Public.
- **Request Body (`LoginRequest`):**
  ```json
  {
    "usernameOrEmail": "abebe@example.com",
    "password": "StrongPassword#2026"
  }
  ```
- **Success Response (`200 OK` — `AuthResponse`):**
  ```json
  {
    "token": "<bearer-token>",
    "expiresInSeconds": 3600,
    "user": {
      "userId": 1,
      "username": "abebe_bikila",
      "email": "abebe@example.com",
      "role": "CUSTOMER"
    }
  }
  ```
- **Possible Status Codes:** `200`, `400`, `401` (`"Invalid credentials."`), `405`, `413`, `500`.

---

### Medicine Search

All medicine search endpoints return `200 OK` with a JSON array of `MedicineSearchResultDto` objects (or `[]` if no matches are found), sorted by `price` ascending, then `pharmacyName` ascending (except coordinate-based `/api/medicines/nearby`, which sorts by `distanceKm` ascending, then `price` ascending). Each result also includes `latitude`, `longitude` (nullable), `distanceKm` (populated for coordinate-based nearby searches), `isPrototype`, and `isEstimated`.

#### `GET /api/medicines/search?name={query}`
- **Purpose:** Partial, case-insensitive search by medicine name across all pharmacies (includes out-of-stock entries with `"available": false`).
- **Authentication:** Public.
- **Query Parameters:** `name` (required, non-blank).
- **Success Response (`200 OK`):**
  ```json
  [
    {
      "medicineId": 1,
      "medicineName": "Paracetamol",
      "description": "500mg pain reliever tablets",
      "category": "Painkiller",
      "manufacturer": "Julphar",
      "pharmacyId": 102,
      "pharmacyName": "Green Cross Pharmacy",
      "pharmacyAddress": "45 Piazza Avenue, Addis Ababa",
      "pharmacyPhone": "+251-11-555-0202",
      "price": 28.00,
      "availableQuantity": 20,
      "available": true
    }
  ]
  ```
- **Possible Status Codes:** `200`, `400` (missing/blank `name` or malformed URL encoding), `405`, `500`.

#### `GET /api/medicines/category?category={category}`
- **Purpose:** Exact, case-insensitive search by category across all pharmacies (all stock levels).
- **Authentication:** Public.
- **Query Parameters:** `category` (required, non-blank).
- **Possible Status Codes:** `200`, `400`, `405`, `500`.

#### `GET /api/medicines/available?name={query}`
- **Purpose:** Partial, case-insensitive search by medicine name, returning only in-stock entries (`availableQuantity > 0`).
- **Authentication:** Public.
- **Query Parameters:** `name` (required, non-blank).
- **Possible Status Codes:** `200`, `400`, `405`, `500`.

#### `GET /api/medicines/compare?name={exactMedicineName}`
- **Purpose:** Compare prices across pharmacies for an exact trimmed medicine name (case-insensitive), excluding out-of-stock entries and sorting lowest price first.
- **Authentication:** Public.
- **Query Parameters:** `name` (required, non-blank).
- **Example Response (`200 OK`):**
  ```json
  [
    {
      "medicineId": 1,
      "medicineName": "Paracetamol",
      "description": "500mg pain reliever tablets",
      "category": "Painkiller",
      "manufacturer": "Julphar",
      "pharmacyId": 102,
      "pharmacyName": "Green Cross Pharmacy",
      "pharmacyAddress": "45 Piazza Avenue, Addis Ababa",
      "pharmacyPhone": "+251-11-555-0202",
      "price": 28.00,
      "availableQuantity": 20,
      "available": true
    },
    {
      "medicineId": 1,
      "medicineName": "Paracetamol",
      "description": "500mg pain reliever tablets",
      "category": "Painkiller",
      "manufacturer": "Julphar",
      "pharmacyId": 101,
      "pharmacyName": "City Care Pharmacy",
      "pharmacyAddress": "12 Bole Road, Addis Ababa",
      "pharmacyPhone": "+251-11-555-0101",
      "price": 35.50,
      "availableQuantity": 50,
      "available": true
    }
  ]
  ```
- **Possible Status Codes:** `200`, `400`, `405`, `500`.

#### `GET /api/medicines/nearby`
- **Purpose:** Search in-stock medicines near customer coordinates using the Haversine formula (or fall back to text-based `pharmacies.address` filtering when coordinates are omitted).
- **Authentication:** Public.
- **Coordinate Mode (Recommended):**
  - `GET /api/medicines/nearby?name={query}&lat={latitude}&lon={longitude}[&radiusKm={km}]`
  - **Query Parameters:**
    - `name` (required, non-blank, max `100` characters)
    - `lat` (required if `lon` is provided; number in `[-90, 90]`)
    - `lon` (required if `lat` is provided; number in `[-180, 180]`)
    - `radiusKm` (optional; positive number `> 0`)
  - **Behavior:** Excludes pharmacies with `NULL` coordinates, excludes entries outside `radiusKm` when supplied, computes `distanceKm`, and sorts by `distanceKm` ascending, then `price` ascending.
- **Address Fallback Mode (Backward-Compatible):**
  - `GET /api/medicines/nearby?name={query}&address={locationKeyword}`
  - **Query Parameters:** `name` (required, non-blank, max `100` characters), `address` (required when `lat`/`lon` are omitted, non-blank, max `255` characters).
- **Example Request:**
  `GET /api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm=5`
- **Example Response (`200 OK`):**
  ```json
  [
    {
      "medicineId": 116,
      "medicineName": "Amoxicillin 250 mg",
      "description": "Broad-spectrum penicillin antibiotic capsules",
      "category": "Antibiotic",
      "manufacturer": "Prototype Reference",
      "pharmacyId": 154,
      "pharmacyName": "Abadir Pharmacy Number_1",
      "pharmacyAddress": "Kebele 3, Woreda 3, Bole Sub City, Addis Ababa",
      "pharmacyPhone": "+251-11-000-0000",
      "price": 120.00,
      "availableQuantity": 25,
      "available": true,
      "latitude": 8.99262,
      "longitude": 38.7814,
      "distanceKm": 0.329,
      "isPrototype": true,
      "isEstimated": true
    }
  ]
  ```
- **Possible Status Codes:** `200`, `400` (missing/blank `name`, invalid/out-of-range `lat`/`lon`, non-positive/invalid `radiusKm`, missing `address` when coordinates omitted, or malformed URL encoding), `405`, `500`.

---

### Medicine Catalog & Pharmacy Inventory Management

#### `GET /api/medicines/catalog?name={query}`
- **Purpose:** Search the shared `medicines` catalog by partial, case-insensitive medicine name.
- **Authentication:** Public.
- **Query Parameters:** `name` (required, non-blank, max `100` characters).
- **Success Response (`200 OK` — `List<MedicineDto>`):**
  ```json
  [
    {
      "medicineId": 1,
      "medicineName": "Paracetamol",
      "description": "500mg pain reliever tablets",
      "category": "Painkiller",
      "manufacturer": "Julphar"
    }
  ]
  ```
- **Possible Status Codes:** `200`, `400`, `405`, `500`.

#### `POST /api/medicines/catalog`
- **Purpose:** Add a new medicine to the shared `medicines` catalog.
- **Authentication / Role:** Bearer token required (`PHARMACY` only).
- **Request Body (`CreateMedicineRequest`):**
  ```json
  {
    "medicineName": "Ibuprofen 400mg",
    "description": "Anti-inflammatory tablets",
    "category": "Painkiller",
    "manufacturer": "Epharm"
  }
  ```
- **Success Response (`201 Created` — `MedicineDto`):** Returns the created catalog entry with `medicineId`.
- **Possible Status Codes:** `201`, `400`, `401`, `403`, `405`, `413`, `500`.

#### `GET /api/pharmacy/inventory`
- **Purpose:** List all medicines in the authenticated pharmacy's inventory (`pharmacyId` is resolved from the Bearer token).
- **Authentication / Role:** Bearer token required (`PHARMACY` only).
- **Success Response (`200 OK` — `List<InventoryItemDto>`):**
  ```json
  [
    {
      "pharmacyId": 101,
      "medicineId": 1,
      "medicineName": "Paracetamol",
      "description": "500mg pain reliever tablets",
      "category": "Painkiller",
      "manufacturer": "Julphar",
      "price": 35.50,
      "quantityAvailable": 50,
      "available": true
    }
  ]
  ```
- **Possible Status Codes:** `200`, `401`, `403`, `405`, `500`.

#### `POST /api/pharmacy/inventory`
- **Purpose:** Add a catalog medicine to the authenticated pharmacy's inventory with price and initial stock.
- **Authentication / Role:** Bearer token required (`PHARMACY` only).
- **Request Body (`AddInventoryRequest`):**
  ```json
  {
    "medicineId": 1,
    "price": 35.50,
    "quantityAvailable": 50
  }
  ```
- **Success Response (`201 Created` — `InventoryItemDto`).**
- **Possible Status Codes:** `201`, `400` (negative price/quantity or missing fields), `401`, `403`, `404` (medicine not found), `405`, `409` (medicine already in this pharmacy's inventory), `413`, `500`.

#### `PATCH /api/pharmacy/inventory/{medicineId}/price`
- **Purpose:** Update the price of a medicine in the authenticated pharmacy's inventory.
- **Authentication / Role:** Bearer token required (`PHARMACY`, owner only).
- **Request Body (`UpdatePriceRequest`):** `{ "price": 38.25 }`
- **Success Response (`200 OK` — `InventoryItemDto`).**
- **Possible Status Codes:** `200`, `400`, `401`, `403`, `404`, `405`, `413`, `500`.

#### `PATCH /api/pharmacy/inventory/{medicineId}/stock`
- **Purpose:** Set the exact available stock quantity (`quantityAvailable`) of a medicine in the authenticated pharmacy's inventory.
- **Authentication / Role:** Bearer token required (`PHARMACY`, owner only).
- **Request Body (`UpdateStockRequest`):** `{ "quantityAvailable": 27 }`
- **Success Response (`200 OK` — `InventoryItemDto`).**
- **Possible Status Codes:** `200`, `400`, `401`, `403`, `404`, `405`, `413`, `500`.

#### `DELETE /api/pharmacy/inventory/{medicineId}`
- **Purpose:** Remove a medicine from the authenticated pharmacy's inventory.
- **Authentication / Role:** Bearer token required (`PHARMACY`, owner only).
- **Success Response (`200 OK`):** `{ "deleted": true, "pharmacyId": 101, "medicineId": 1 }`
- **Possible Status Codes:** `200`, `400`, `401`, `403`, `404`, `405`, `500`.

---

### Reservations

#### `POST /api/reservations`
- **Purpose:** Create a new `PENDING` reservation for the authenticated customer. (`customerId` is taken from the verified Bearer token—never from the request body.)
- **Authentication / Role:** Bearer token required (`CUSTOMER` only).
- **Request Body (`CreateReservationRequest`):**
  ```json
  {
    "pharmacyId": 102,
    "items": [
      {
        "medicineId": 1,
        "quantity": 5
      }
    ]
  }
  ```
- **Success Response (`201 Created` — `ReservationResponse`):**
  ```json
  {
    "reservationId": 10,
    "customerId": 1,
    "pharmacyId": 102,
    "status": "PENDING",
    "createdAt": "2026-12-15T10:35:00.123456",
    "updatedAt": "2026-12-15T10:35:00.123456",
    "items": [
      {
        "itemId": 15,
        "medicineId": 1,
        "quantity": 5,
        "unitPrice": 28.00,
        "totalPrice": 140.00
      }
    ]
  }
  ```
- **Possible Status Codes:** `201`, `400`, `401`, `403`, `404` (pharmacy not found), `405`, `413`, `500`.

#### `GET /api/reservations/customer`
- **Purpose:** List all reservations belonging to the authenticated customer.
- **Authentication / Role:** Bearer token required (`CUSTOMER` only).
- **Success Response (`200 OK`):** JSON array of `ReservationResponse` objects.
- **Possible Status Codes:** `200`, `401`, `403`, `405`, `500`.

#### `GET /api/reservations/pharmacy` *(optional `?status=PENDING|APPROVED|REJECTED|CANCELLED`)*
- **Purpose:** List reservations belonging to the authenticated pharmacy owner's pharmacy.
- **Authentication / Role:** Bearer token required (`PHARMACY` only).
- **Query Parameters:** `status` (optional; must match `ReservationStatus`).
- **Success Response (`200 OK`):** JSON array of `ReservationResponse` objects.
- **Possible Status Codes:** `200`, `400` (invalid `status`), `401`, `403`, `405`, `500`.

#### `GET /api/reservations/{id}`
- **Purpose:** Retrieve details for a single reservation owned by the authenticated customer or pharmacy.
- **Authentication / Role:** Bearer token required (`CUSTOMER` or `PHARMACY`, owner only).
- **Path Parameters:** `id` (positive integer).
- **Success Response (`200 OK`):** `ReservationResponse`.
- **Possible Status Codes:** `200`, `400` (invalid `id`), `401`, `403` (`"Access denied."`), `404` (`"Reservation not found."`), `405`, `500`.

#### `PATCH /api/reservations/{id}/approve`
- **Purpose:** Atomically approve a `PENDING` reservation belonging to the authenticated pharmacy and deduct inventory stock.
- **Authentication / Role:** Bearer token required (`PHARMACY`, owner only).
- **Success Response (`200 OK`):** Updated `ReservationResponse` with `"status": "APPROVED"`.
- **Possible Status Codes:** `200`, `400`, `401`, `403`, `404`, `405`, `409` (insufficient stock or non-pending status), `500`.

#### `PATCH /api/reservations/{id}/reject`
- **Purpose:** Reject a `PENDING` reservation belonging to the authenticated pharmacy.
- **Authentication / Role:** Bearer token required (`PHARMACY`, owner only).
- **Success Response (`200 OK`):** Updated `ReservationResponse` with `"status": "REJECTED"`.
- **Possible Status Codes:** `200`, `400`, `401`, `403`, `404`, `405`, `409` (non-pending status), `500`.

#### `PATCH /api/reservations/{id}/cancel`
- **Purpose:** Cancel a `PENDING` reservation belonging to the authenticated customer.
- **Authentication / Role:** Bearer token required (`CUSTOMER`, owner only).
- **Success Response (`200 OK`):** Updated `ReservationResponse` with `"status": "CANCELLED"`.
- **Possible Status Codes:** `200`, `400`, `401`, `403`, `404`, `405`, `409` (non-pending status), `500`.

---

## 5. Error Handling

All errors return an `ErrorResponse` JSON payload:
```json
{
  "status": 401,
  "error": "Unauthorized",
  "message": "Missing Authorization header.",
  "timestamp": "2026-12-15T10:35:00.123456Z"
}
```

| Status | Reason | When Produced |
| :--- | :--- | :--- |
| `400` | Bad Request | Empty body, malformed JSON, missing/blank/oversized/invalid fields or query params, malformed URL encoding, more than 50 reservation items, non-positive or overflowing quantities, invalid reservation ID or status filter. |
| `401` | Unauthorized | Missing `Authorization: Bearer ...` header, invalid signature, malformed/expired/future-issued/unsupported-role token, or invalid login credentials. |
| `403` | Forbidden | Wrong role (`CUSTOMER` vs `PHARMACY`), unsupported role on login/register, or accessing/modifying another account's reservation. |
| `404` | Not Found | Unknown route, missing pharmacy on reservation creation, or missing reservation ID. |
| `405` | Method Not Allowed | Using an unsupported HTTP method on an existing route. |
| `409` | Conflict | Duplicate username/email on registration, insufficient stock on approval, or attempting to approve/reject/cancel a non-`PENDING` reservation. |
| `413` | Payload Too Large | Request body exceeds `64 KB` (`65,536` bytes). |
| `429` | Too Many Requests | Client IP exceeded the authentication rate limit (`Retry-After: <seconds>` header included). |
| `500` | Internal Server Error | Unexpected `SQLException` or server error (returns generic `"An unexpected error occurred."` without stack traces or SQL details). |
| `503` | Service Unavailable | Active request concurrency gate (`API_THREAD_POOL_SIZE` permits) is saturated (`ErrorResponse` JSON without `Retry-After`). |

### Authentication Rate Limiting

- **Protected Routes (per client IP, independent counters per route):**
  - `POST /api/auth/login` (default: `5` requests per `900` seconds / 15 minutes)
  - `POST /api/auth/register/customer` (default: `5` requests per `900` seconds / 15 minutes)
  - `POST /api/auth/register/pharmacy` (default: `5` requests per `900` seconds / 15 minutes)
- **Unaffected Requests:** `OPTIONS` preflight requests, `/api/health`, `/api/medicines/*`, and `/api/reservations*` are not counted against authentication rate limits.
- **Client Handling:** When receiving `429 Too Many Requests`, clients should read the `Retry-After` response header (in seconds) and wait at least that duration before retrying.

### Input Validation & Size Limits

- **Request Body:** Maximum `64 KB` (`65,536` bytes; returns `413 Payload Too Large` if exceeded).
- **Authentication & Registration Fields:**
  - `username`: required, max `50` characters
  - `email` / `loginEmail` / `contactEmail`: required, valid email format, max `254` characters
  - `password`: required, `8`–`128` characters (`400` if blank or `> 128` on login)
  - `phoneNumber`: required, max `20` characters
  - `address`: required, max `255` characters
  - `pharmacyName`: required, max `120` characters
  - `openingHours`: required, max `100` characters (aligned with `pharmacies.opening_hours VARCHAR(100)`)
- **Search Query Parameters:**
  - `name`: required, max `100` characters
  - `category`: required, max `100` characters
  - `address`: required, max `255` characters
- **Reservation Creation (`POST /api/reservations`):**
  - `items`: required, `1`–`50` items per request
  - `medicineId` & `quantity`: must be positive integers (`> 0`); duplicate `medicineId` entries are merged safely and return `400 Bad Request` if the combined quantity overflows `Integer.MAX_VALUE` (`"Combined reservation quantity exceeds the allowed limit."`).

---

## 6. Authorization Matrix

| Endpoint | Access Level |
| :--- | :--- |
| `GET /api/health` | Public |
| `POST /api/auth/register/customer` | Public |
| `POST /api/auth/register/pharmacy` | Public |
| `POST /api/auth/login` | Public |
| `GET /api/medicines/search` | Public |
| `GET /api/medicines/category` | Public |
| `GET /api/medicines/available` | Public |
| `GET /api/medicines/compare` | Public |
| `GET /api/medicines/nearby` | Public |
| `POST /api/reservations` | `CUSTOMER` |
| `GET /api/reservations/customer` | `CUSTOMER` |
| `GET /api/reservations/pharmacy` | `PHARMACY` |
| `GET /api/reservations/{id}` | `CUSTOMER` or `PHARMACY` (owner only) |
| `PATCH /api/reservations/{id}/approve` | `PHARMACY` (owner only) |
| `PATCH /api/reservations/{id}/reject` | `PHARMACY` (owner only) |
| `PATCH /api/reservations/{id}/cancel` | `CUSTOMER` (owner only) |

---

## 7. Reservation Workflow

- **Valid Transitions (from `PENDING` only):**
  - `PENDING` → `APPROVED` (performed by owning `PHARMACY`)
  - `PENDING` → `REJECTED` (performed by owning `PHARMACY`)
  - `PENDING` → `CANCELLED` (performed by owning `CUSTOMER`)
- **Stock & Price Snapshot Behavior:**
  - **Creation (`POST /api/reservations`):** Snapshots each item's current `inventory.price` into `reservation_items.unit_price` and merges duplicate `medicineId` lines. **Stock is NOT deducted at creation time.**
  - **Approval (`PATCH /api/reservations/{id}/approve`):** Executes inside a JDBC transaction with row-level locks (`SELECT ... FOR UPDATE`) on the reservation and required `inventory` rows (in ascending `medicine_id` order). If all items have sufficient stock, quantities are deducted atomically and status becomes `APPROVED`. If any item lacks stock, no stock is modified and `409 Conflict` is returned.

---

## 8. Mobile Application Integration & CORS

1. **Register or Log In:** Call `/api/auth/register/customer`, `/api/auth/register/pharmacy`, or `/api/auth/login` and read `token` and `expiresInSeconds`.
2. **Store Token Securely:** Save the token in platform secure storage (e.g., Android EncryptedSharedPreferences / Keystore, iOS Keychain).
3. **Attach Bearer Token:** Include `Authorization: Bearer <token>` on all `/api/reservations*` requests.
4. **Public Search:** Call `/api/medicines/*` endpoints directly without requiring authentication.
5. **Create & Track Reservations:** Submit `POST /api/reservations` (omitting `customerId`), poll or refresh `/api/reservations/customer` or `/api/reservations/{id}` to track status, and handle `401` by prompting re-login and `409` by informing the user of stock/status conflicts.
6. **Production HTTPS:** Always point production mobile builds to an **HTTPS** reverse-proxy URL, never plain HTTP.

### CORS & Browser Preflight Behavior
- **Allowed Methods:** `GET, POST, PATCH, DELETE, OPTIONS`
- **Allowed Request Headers:** `Content-Type, Authorization`
- **Preflight (`OPTIONS`):** Returns `204 No Content` without requiring a Bearer token and without executing controller business logic.
- **Origin Policy (`API_ALLOWED_ORIGINS`):** Defaults to `*` for local development. In production browser deployments, set `API_ALLOWED_ORIGINS` to explicit origins (e.g., `API_ALLOWED_ORIGINS=https://app.example.com`). `Access-Control-Allow-Credentials` is never enabled.
- **Native Mobile Clients:** Native Android/iOS HTTP clients do not enforce browser CORS restrictions, so restricting `API_ALLOWED_ORIGINS` for browser security will not break native mobile requests.

---

## 9. Resource Management, Timeouts, & Current Limitations

- **Application-Enforced Limits:**
  - `ApiServer` enforces an application-level `Semaphore` concurrency gate (`API_THREAD_POOL_SIZE=10` active permits) wrapping all registered routes. Excess concurrent requests fail `tryAcquire()` immediately and receive **HTTP `503 Service Unavailable`** (`ErrorResponse` JSON + security/CORS headers, no `Retry-After`), releasing permits in a `finally` block.
  - `ApiServer` uses a bounded `ThreadPoolExecutor` (`threadPoolSize + 2` fixed threads for fast `503` rejection, `ArrayBlockingQueue<>(API_MAX_QUEUED_REQUESTS=100)`, named non-daemon threads `medfinder-api-N`). When the queue is saturated and the server is active, `SafeOverloadRejectionHandler` runs the task on the caller thread so `wrapWithConcurrencyGate` can immediately send `503` instead of silently discarding exchanges; after shutdown, rejected tasks are not executed. (Under extreme OS TCP-backlog exhaustion, HTTP `503` cannot be guaranteed.)
  - `HttpHelper.readBodyWithLimit` enforces a `64 KB` body limit (`413 Payload Too Large`) and closes request/response streams via `try-with-resources`.
  - `ApiServer.stop()` stops accepting new connections, waits up to `API_SHUTDOWN_GRACE_SECONDS` (`10s`) for active tasks, forces `shutdownNow()` if needed, preserves thread interruption status, and is idempotent.
- **JDBC-Enforced Timeouts:**
  - `DatabaseConnection` configures PostgreSQL JDBC `connectTimeout` (`15s`) and `socketTimeout` (`30s`) to prevent hung database socket calls.
- **Reverse-Proxy Requirements & Unsupported Features:**
  - **No built-in TLS or socket read/write timeouts in JDK `HttpServer`:** `com.sun.net.httpserver.HttpServer` serves plain HTTP only and does not expose configurable per-server socket read/write timeouts. In production, deploy behind a TLS-terminating reverse proxy (Nginx, Caddy, cloud LB) with explicit client read/write/header timeouts to protect against slow-client (Slowloris) attacks.
  - **Coordinate-based nearby search:** `/api/medicines/nearby` supports `lat`, `lon`, and optional `radiusKm` using Haversine distance calculation (with `address` preserved as a fallback). Pharmacies with `NULL` coordinates are safely excluded from coordinate-based nearby queries.
  - **No pharmacy inventory management HTTP endpoints yet:** Inventory CRUD exists in `InventoryRepository` but is not yet exposed over HTTP controllers.
  - **No token revocation/refresh endpoint:** Tokens are stateless HMAC-SHA256 tokens valid until `expiresAt`.
## 10. HTTP Status Codes Reference

| Status Code | Meaning | Typical Cause |
| :--- | :--- | :--- |
| 200 OK | Request succeeded | Medicine search, pharmacy lookup, or update completed |
| 201 Created | Resource created | New reservation or inventory record added |
| 400 Bad Request | Invalid input | Missing required fields or invalid query parameters |
| 401 Unauthorized | Authentication failed | Missing or expired bearer token |
| 403 Forbidden | Access denied | User role lacks permission for the requested pharmacy |
| 404 Not Found | Resource not found | Requested medicine ID or pharmacy ID does not exist