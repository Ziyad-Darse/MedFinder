# MedFinder REST API — Security Audit Report

**Stage:** Stage 8, Step 5 — Final API Security Audit and Vulnerability Review  
**Scope:** Full inspection of authentication, authorization, input validation, reservation/inventory integrity, sensitive data exposure, token security, HTTP/deployment security, and database security.  
**Status:** Inspection-only audit (no application code modified).

---

## 1. Executive Summary

The MedFinder REST API demonstrates a solid core security posture for a Core Java / JDBC backend:
- **Zero CRITICAL vulnerabilities** were identified.
- **SQL Injection** is consistently prevented via `PreparedStatement` parameterization across all repositories.
- **Password storage** uses `PBKDF2WithHmacSHA256` with `SecureRandom` 16-byte salts and constant-time `MessageDigest.isEqual()` verification, and passwords/hashes are never exposed in `User`, `Customer`, `UserDto`, or `AuthResponse`.
- **Authorization and ownership** on reservation endpoints are strictly enforced using verified `AuthContext` identities rather than client-supplied IDs.
- **Concurrency and inventory integrity** during reservation approval are protected by `SELECT ... FOR UPDATE` row locks (ordered by `medicine_id` ascending) inside atomic JDBC transactions.

The primary risks before public production deployment are **infrastructure and abuse-prevention gaps** typical of a local-development JDK `HttpServer` setup:
- **HIGH:** Missing rate limiting / brute-force protection on authentication endpoints (`SEC-001`), and plain HTTP transport without built-in TLS (`SEC-002`).
- **MEDIUM:** Unbounded string/array input lengths (`SEC-003`), fixed 10-thread executor without HTTP read/response timeouts (`SEC-004`), and per-request JDBC connections without pooling (`SEC-005`).

---

## 2. Findings Summary by Severity

| Severity | Count | Finding IDs |
|---|---|---|
| **CRITICAL** | 0 | — |
| **HIGH** | 2 | `SEC-001`, `SEC-002` |
| **MEDIUM** | 3 | `SEC-003`, `SEC-004`, `SEC-005` |
| **LOW** | 6 | `SEC-006`, `SEC-007`, `SEC-008`, `SEC-009`, `SEC-010`, `SEC-011` |
| **INFORMATIONAL** | 4 | `SEC-012`, `SEC-013`, `SEC-014`, `SEC-015` |
| **PASS (Verified Controls)** | 18 | Listed in Section 3 |

---

## 3. Verified Security Controls (PASS)

| Area | Control | Evidence |
|---|---|---|
| Authentication | No plaintext password storage | `UserRepository.createUser` hashes via `PasswordUtil.hashPassword` before `INSERT INTO users`. |
| Authentication | Unique random salts + constant-time check | `PasswordUtil` generates a fresh 16-byte `SecureRandom` salt per password and verifies with `MessageDigest.isEqual`. |
| Authentication | No account enumeration in login errors | `AuthController.handleLogin` returns `401 Invalid credentials.` for both unknown users and wrong passwords. |
| Authentication | Duplicate username/email prevention | `UserRepository.createUser` catches PostgreSQL `23505` and `AuthController` maps it to `409 Conflict`. |
| Authentication | No password/hash leakage in responses | `UserDto.fromUser` only maps `userId`, `username`, `email`, `role`; `UserRepository` uses password-free `User` constructor. |
| Authorization | Role-based access control | `ReservationController` enforces `CUSTOMER` for `POST /api/reservations`, `GET /customer`, `PATCH /{id}/cancel` and `PHARMACY` for `GET /pharmacy`, `PATCH /{id}/approve`, `PATCH /{id}/reject`. |
| Authorization | Identity derived from verified token only | `ReservationController` uses `auth.getUserId()` and `pharmacyRepository.findByOwnerUserId(auth.getUserId())`, never trusting client-supplied IDs. |
| Authorization | Ownership check on `GET /api/reservations/{id}` | `ReservationController.handleGetReservationById` verifies `reservation.getCustomerId() == auth.getUserId()` (customer) or `reservation.getPharmacyId() == pharmacy.getPharmacyId()` (pharmacy), returning `403` otherwise. |
| Input Validation | Parameterized SQL queries | All 6 repositories use `PreparedStatement` with `?` placeholders for all user inputs. |
| Input Validation | Request body size limit | `HttpHelper.readBodyWithLimit` enforces `MAX_BODY_BYTES = 64 * 1024` (64 KB) and returns `413 Payload Too Large`. |
| Input Validation | Malformed JSON & URL encoding handling | `HttpHelper.readJsonBody` catches `JsonParseException` (`400`); `SearchController`/`ReservationController` catch `IllegalArgumentException` from `URLDecoder.decode` (`400`). |
| Reservation Integrity | Atomic approval with row-level locking | `ReservationRepository.approveReservation` locks the reservation row and inventory rows (`FOR UPDATE` in ascending `medicine_id` order) inside one transaction. |
| Reservation Integrity | State machine & price snapshots | Only `PENDING` reservations can be approved/rejected/cancelled; `unit_price` is snapshotted at creation time. |
| Sensitive Data | Safe generic error responses | `HttpHelper.handleException` maps unexpected exceptions to `500 Internal Server Error` (`"An unexpected error occurred."`) without stack traces or SQL details. |
| Token Security | HMAC-SHA256, role, `iat`, `exp`, secret length | `TokenService` verifies signature with `MessageDigest.isEqual`, restricts roles to `CUSTOMER`/`PHARMACY`, enforces `30s` clock-skew on `iat`, checks `exp > iat` and `now < exp`, and requires `>= 32` byte secret. |
| HTTP Security | Security headers & CORS | `HttpHelper.addStandardHeaders` sets `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control: no-store`, `Content-Type: application/json; charset=UTF-8`, `GET, POST, PATCH, OPTIONS`, and omits `Access-Control-Allow-Credentials`. |
| HTTP Security | Localhost default binding | `ApiServer` defaults `API_HOST` to `127.0.0.1`. |
| Database Security | Credential isolation & `.gitignore` | `.env` is excluded in `.gitignore`; `.env.example` contains placeholders only; `DatabaseConnection` never prints credentials. |

---

## 4. Detailed Findings

### `SEC-001` — Missing Rate Limiting and Brute-Force Protection *(REMEDIATED — Single-Instance In-Memory)*
- **Severity:** HIGH *(Mitigated for single-instance deployment in Stage 8, Step 7)*
- **Affected Component:** `src/com/medfinder/security/RateLimiter.java`, `src/com/medfinder/api/ApiServer.java`, `src/com/medfinder/api/HttpHelper.java`
- **Remediation Implemented:** Added thread-safe sliding-window `RateLimiter` using `System.nanoTime()` and integrated per-IP, per-route rate limiting (`POST /api/auth/login`, `/api/auth/register/customer`, `/api/auth/register/pharmacy`, default `5` requests per `900` seconds) before `AuthController` executes. Excess requests receive `429 Too Many Requests` with `Retry-After` and standard security/CORS headers.
- **Remaining Limitations:** In-memory state resets on server restart, is not shared across multiple backend instances, does not block distributed botnets using rotating IPs, and relies on socket remote IP (reverse-proxy deployments must configure trusted-proxy IP forwarding carefully).

---

### `SEC-002` — Plain HTTP Transport Without Built-In TLS/HTTPS
- **Severity:** HIGH
- **Affected Component:** `src/com/medfinder/api/ApiServer.java`
- **Description:** `ApiServer` uses `com.sun.net.httpserver.HttpServer`, which serves unencrypted HTTP only.
- **Evidence:** `ApiServer.start()` calls `HttpServer.create(new InetSocketAddress(host, requestedPort), 0)` (line 100).
- **Potential Impact:** If exposed beyond `127.0.0.1` (e.g., to a physical mobile device over Wi-Fi or the public internet), Bearer tokens, login passwords, and customer/reservation data are transmitted in cleartext and vulnerable to interception or modification.
- **Recommended Correction:** Keep `API_HOST=127.0.0.1` for local development and deploy behind a TLS-terminating reverse proxy (e.g., Nginx, Caddy, or cloud load balancer) with HTTPS enforced in staging/production.
- **Blocks Production Deployment?** **Yes** (and blocks non-local mobile integration unless fronted by HTTPS).

---

### `SEC-003` — Missing Maximum Length Limits on Strings and Reservation Item Lists
- **Severity:** MEDIUM
- **Affected Component:** `src/com/medfinder/service/AuthService.java`, `src/com/medfinder/controller/ReservationController.java`, `src/com/medfinder/controller/SearchController.java`
- **Description:** While `HttpHelper.MAX_BODY_BYTES` caps total JSON body size at `64 KB`, individual fields (e.g., `password`, `username`, `address`, search query parameters) and the `items` list in `CreateReservationRequest` have no upper bounds.
- **Evidence:**
  - `AuthService.validatePasswordStrength` checks `rawPassword.length() < 8` with no maximum length.
  - `ReservationController.handleCreateReservation` iterates over `reqItems` without capping list size; `ReservationRepository.createReservation` executes one `SELECT` and one `INSERT` per unique item.
  - `SearchController.requireParam` does not cap query parameter length.
- **Potential Impact:** A 50 KB password triggers expensive PBKDF2 CPU work; a reservation request with thousands of items within 64 KB triggers thousands of sequential SQL round-trips, degrading database and server availability.
- **Recommended Correction:** Enforce sensible maximum lengths (e.g., `password <= 128`, `username <= 64`, `email <= 254`, `address <= 255`, search query `<= 100`, reservation `items.size() <= 50`).
- **Blocks Production Deployment?** **No**, but recommended before public/mobile rollout.

---

### `SEC-004` — Fixed Thread Pool Without HTTP Request/Response Timeouts *(PARTIALLY REMEDIATED — Stage 8, Step 8)*
- **Severity:** MEDIUM
- **Affected Component:** `src/com/medfinder/api/ApiServer.java`, `src/com/medfinder/api/ApiExecutorFactory.java`, `src/com/medfinder/config/DatabaseConnection.java`
- **Remediation Implemented:** Replaced the unbounded `LinkedBlockingQueue` (`Executors.newFixedThreadPool(10)`) with a `Semaphore` concurrency gate (`API_THREAD_POOL_SIZE=10` active permits returning HTTP `503` immediately on saturation without `Retry-After`) backed by a bounded `ThreadPoolExecutor` (`threadPoolSize + 2` threads, `ArrayBlockingQueue<>(API_MAX_QUEUED_REQUESTS=100)`, named `medfinder-api-N` threads, non-discarding caller-gate fallback when active, and strict post-shutdown rejection), idempotent graceful shutdown (`API_SHUTDOWN_GRACE_SECONDS=10`), `try-with-resources` request stream closing, and JDBC `connectTimeout` (`15s`) and `socketTimeout` (`30s`).
- **Remaining Limitations:** JDK `com.sun.net.httpserver.HttpServer` does not provide configurable per-server socket read/write timeouts (and OS-level TCP backlog drops cannot return `503`), so slow-client (Slowloris) protection still requires a reverse proxy with client read/write timeouts in production.

---

### `SEC-005` — Per-Request JDBC Connections Without Connection Pooling
- **Severity:** MEDIUM
- **Affected Component:** `src/com/medfinder/config/DatabaseConnection.java`
- **Description:** Every repository method opens a fresh `DriverManager.getConnection(...)` TCP/TLS connection to the Supabase Session Pooler and closes it after the query.
- **Evidence:** `DatabaseConnection.getConnection()` (lines 31–53) creates a new connection on every call.
- **Potential Impact:** Under concurrent API traffic, opening many simultaneous TLS connections increases latency and risks exhausting Supabase Session Pooler connection limits, causing `500` errors.
- **Recommended Correction:** Introduce lightweight connection pooling (e.g., HikariCP) or reuse connections carefully at a later stage before production load.
- **Blocks Production Deployment?** **No** for low-traffic demos, **recommended** before production load.

---

### `SEC-006` — Unescaped SQL `LIKE` Wildcards in Search Queries
- **Severity:** LOW
- **Affected Component:** `src/com/medfinder/repository/InventoryRepository.java`
- **Description:** Search methods wrap user input in `"%" + term + "%"` for `LIKE LOWER(?)` without escaping literal `%`, `_`, or `\` characters.
- **Evidence:** `InventoryRepository.java` lines 255, 283, 305, 329–330.
- **Potential Impact:** Not SQL injection (parameters are bound via `PreparedStatement`), but a client sending `name=%` or `___` matches all inventory rows across all pharmacies, bypassing normal search specificity.
- **Recommended Correction:** Escape `\`, `%`, and `_` in search terms and append `ESCAPE '\'` in SQL `LIKE` predicates.
- **Blocks Production Deployment?** **No**.

---

### `SEC-007` — Timing Side-Channel in `UserRepository.authenticate`
- **Severity:** LOW
- **Affected Component:** `src/com/medfinder/repository/UserRepository.java`
- **Description:** When no user matches `usernameOrEmail`, `authenticate()` returns `null` immediately without running PBKDF2; when a user exists, it executes `120,000` PBKDF2 iterations.
- **Evidence:** `UserRepository.authenticate` (lines 86–93).
- **Potential Impact:** An attacker measuring response times can statistically infer whether a username or email is registered.
- **Recommended Correction:** Perform a dummy `PasswordUtil.verifyPassword` against a precomputed dummy hash when no user row is found so response timing is uniform.
- **Blocks Production Deployment?** **No**.

---

### `SEC-008` — `ArithmeticException` on Duplicate Item Quantity Overflow Returns `500`
- **Severity:** LOW
- **Affected Component:** `src/com/medfinder/repository/ReservationRepository.java`, `src/com/medfinder/controller/ReservationController.java`
- **Description:** `ReservationRepository.createReservation` uses `Math.addExact(current, item.getQuantity())` when merging duplicate `medicineId`s (line 62). If an attacker submits two items with the same `medicineId` whose quantities sum past `Integer.MAX_VALUE`, `Math.addExact` throws `ArithmeticException`, which `ReservationController.handleCreateReservation` does not catch as `400`, resulting in `500 Internal Server Error`.
- **Evidence:** `ReservationRepository.java` line 62; `ReservationController.java` lines 159–165.
- **Potential Impact:** Clients can trigger `500` responses via crafted overflow quantities (no data corruption occurs because the transaction rolls back).
- **Recommended Correction:** Catch `ArithmeticException` (or validate max quantity per item/reservation) and return `400 Bad Request`.
- **Blocks Production Deployment?** **No**.

---

### `SEC-009` — Absence of Security Audit Logging
- **Severity:** LOW
- **Affected Component:** `src/com/medfinder/api/HttpHelper.java`, `src/com/medfinder/controller/AuthController.java`, `src/com/medfinder/controller/ReservationController.java`
- **Description:** Failed logins, `401`/`403` authorization denials, and unexpected `500` exceptions are not logged server-side (while ensuring secrets/passwords are never logged).
- **Evidence:** `HttpHelper.handleException` (lines 117–125) returns `ErrorResponse` without logging; `AuthController.handleLogin` throws `401` without logging.
- **Potential Impact:** Operators have no audit trail to detect brute-force attacks, authorization probing, or internal server errors in production.
- **Recommended Correction:** Add structured server-side logging (e.g., `java.util.logging`) for authentication failures, `403` denials, and `500` stack traces (never logging passwords, tokens, or `.env` values).
- **Blocks Production Deployment?** **No**.

---

### `SEC-010` — Potential `long` Overflow in `TokenService.generateToken` for Extreme TTL Values
- **Severity:** LOW
- **Affected Component:** `src/com/medfinder/security/TokenService.java`
- **Description:** `long expiresAt = issuedAt + ttlSeconds;` (line 63) does not use `Math.addExact`.
- **Evidence:** `TokenService.java` lines 36–40 and 63.
- **Potential Impact:** Only reachable if an administrator configures `API_TOKEN_TTL_SECONDS` near `Long.MAX_VALUE` (and `verifyToken` would subsequently reject the negative `expiresAt`).
- **Recommended Correction:** Use `Math.addExact(issuedAt, ttlSeconds)` or cap `API_TOKEN_TTL_SECONDS` to a reasonable maximum (e.g., 30 days).
- **Blocks Production Deployment?** **No**.

---

### `SEC-011` — `DB_SSLMODE=require` Does Not Verify Server Certificate/Hostname
- **Severity:** LOW
- **Affected Component:** `src/com/medfinder/config/DatabaseConnection.java`
- **Description:** `DEFAULT_SSL_MODE` is `"require"`, which encrypts the PostgreSQL connection but does not validate the server CA certificate or hostname (`verify-full`).
- **Evidence:** `DatabaseConnection.java` line 21.
- **Potential Impact:** Theoretical MITM risk on the database connection if network routing between the backend host and Supabase is compromised.
- **Recommended Correction:** In production, configure Supabase's CA certificate and set `DB_SSLMODE=verify-full` where supported by the deployment environment.
- **Blocks Production Deployment?** **No**.

---

### `SEC-012` — `API_ALLOWED_ORIGINS` Defaults to `*` for Local Development
- **Severity:** INFORMATIONAL
- **Affected Component:** `src/com/medfinder/api/HttpHelper.java`, `.env.example`
- **Description:** When `API_ALLOWED_ORIGINS` is unset, `HttpHelper` defaults to `*` (`allowAllOrigins = true`). `Access-Control-Allow-Credentials` is never set.
- **Evidence:** `HttpHelper.java` lines 43–48, 171–179.
- **Recommended Correction:** Set `API_ALLOWED_ORIGINS` to explicit production frontend origins in `.env` / environment variables before deploying browser clients.
- **Blocks Production Deployment?** **No** (if configured in production `.env`).

---

### `SEC-013` — Stateless Tokens Cannot Be Revoked Before Expiration
- **Severity:** INFORMATIONAL
- **Affected Component:** `src/com/medfinder/security/TokenService.java`
- **Description:** HMAC-SHA256 tokens are stateless and remain valid until `expiresAt` (default 1 hour). There is no logout/revocation blocklist.
- **Evidence:** `TokenService.verifyToken` (lines 78–138).
- **Recommended Correction:** Keep TTL short (e.g., 15–60 minutes) and consider a token revocation table or refresh-token flow in a future stage if immediate logout/revocation is required.
- **Blocks Production Deployment?** **No**.

---

### `SEC-014` — PBKDF2 Iteration Count (`120,000`)
- **Severity:** INFORMATIONAL
- **Affected Component:** `src/com/medfinder/util/PasswordUtil.java`
- **Description:** `DEFAULT_ITERATIONS` is `120_000` for `PBKDF2WithHmacSHA256`.
- **Evidence:** `PasswordUtil.java` line 15.
- **Recommended Correction:** Consider increasing to `310,000–600,000` (OWASP 2023 guidance) when hardware capacity allows, noting that existing stored hashes embed their own iteration count and remain backward-compatible.
- **Blocks Production Deployment?** **No**.

---

### `SEC-015` — `double` Used for Price in `ReservationItem` Domain Model
- **Severity:** INFORMATIONAL
- **Affected Component:** `src/com/medfinder/repository/ReservationRepository.java`, `src/com/medfinder/dto/ReservationItemResponse.java`
- **Description:** The database stores `NUMERIC(10, 2)` and `ReservationItemResponse` exposes `BigDecimal` scaled to 2 decimal places (`HALF_UP`), but `ReservationItem` in `com.medfinder.model` holds `double price`.
- **Evidence:** `ReservationRepository.java` lines 126, 469; `ReservationItemResponse.java` lines 28, 40.
- **Recommended Correction:** Retain current behavior for Stage 1 compatibility; migrate `ReservationItem.price` to `BigDecimal` only if domain model refactoring is approved later.
- **Blocks Production Deployment?** **No**.
