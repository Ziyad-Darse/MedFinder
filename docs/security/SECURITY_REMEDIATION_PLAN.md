# MedFinder REST API — Prioritized Security Remediation Plan

**Based on:** `docs/security/SECURITY_AUDIT_REPORT.md`  
**Status:** Proposed plan awaiting user review (no fixes implemented yet).

---

## Phase 1: Fix Before Mobile Integration

1. **`SEC-003` (MEDIUM) — Add Upper Bounds on Input Lengths and Reservation Item Counts** *(COMPLETED in Stage 8, Step 6)*
   - Enforced max lengths in `AuthService` / `AuthController` / `SearchController` and max 50 items in `ReservationService` / `ReservationController`.

2. **`SEC-008` (LOW) — Handle Quantity Overflow Gracefully as `400 Bad Request`** *(COMPLETED in Stage 8, Step 6)*
   - Caught `ArithmeticException` from `Math.addExact` in `ReservationService` and `ReservationRepository` and mapped it to HTTP `400`.

3. **`SEC-002` (HIGH, Network/Mobile Context) — Use HTTPS for Non-Local Mobile Testing**
   - For emulator/simulator testing on `127.0.0.1`, local HTTP is acceptable.
   - Before testing from a physical mobile device over Wi-Fi or staging, front `ApiServer` with a TLS-terminating reverse proxy (Nginx/Caddy) so Bearer tokens and passwords are never sent in cleartext.

---

## Phase 2: Fix Before Public Production Deployment

These items **block public production deployment** and must be completed before exposing the API to the internet:

1. **`SEC-002` (HIGH) — Mandatory TLS/HTTPS Termination**
   - Deploy `ApiServer` bound to `127.0.0.1` behind a production TLS reverse proxy (Nginx, Caddy, or managed load balancer) with HTTPS only.

2. **`SEC-001` (HIGH) — Authentication Rate Limiting / Brute-Force Protection** *(COMPLETED for single-instance in Stage 8, Step 7)*
   - Implemented `RateLimiter.java` and `ApiServer` per-IP sliding-window limits (`5` requests / `900s`) returning `429` + `Retry-After`.
   - **Remaining production requirement:** If scaling to multiple backend instances or running behind a reverse proxy, add distributed rate limiting (e.g., Redis/API gateway) and explicit trusted-proxy IP handling.

3. **`SEC-012` (INFORMATIONAL) — Restrict `API_ALLOWED_ORIGINS`**
   - Replace `API_ALLOWED_ORIGINS=*` in production environment configuration with the exact allowlisted web/app origins.

4. **`SEC-004` (MEDIUM) — Configure Request Timeouts & Reverse Proxy Buffering** *(PARTIALLY REMEDIATED in Stage 8, Step 8)*
   - `Semaphore` concurrency gate (`API_THREAD_POOL_SIZE` active permits -> fast HTTP `503`), bounded `ThreadPoolExecutor` (`ArrayBlockingQueue<>(API_MAX_QUEUED_REQUESTS)` + non-discarding fallback), graceful shutdown (`API_SHUTDOWN_GRACE_SECONDS`), stream `try-with-resources`, and JDBC `connectTimeout`/`socketTimeout` are implemented.
   - **Remaining production requirement:** Configure reverse-proxy client read/write/header timeouts in front of `ApiServer`, because JDK `HttpServer` does not expose per-server socket read/write timeouts.

5. **`SEC-009` (LOW) — Add Structured Security Audit Logging**
   - Log failed login attempts, `401`/`403` denials, and `500` server errors using `java.util.logging` without logging passwords, tokens, or `.env` secrets.

---

## Phase 3: Improvements for Later Stages

These items improve resilience, defense-in-depth, and performance, and can be scheduled after core mobile integration:

1. **`SEC-005` (MEDIUM) — Introduce JDBC Connection Pooling**
   - Replace per-call `DriverManager.getConnection()` in `DatabaseConnection` with a connection pool (e.g., HikariCP) to improve concurrency and avoid exhausting Supabase Session Pooler limits.

2. **`SEC-006` (LOW) — Escape SQL `LIKE` Wildcards**
   - Escape `\`, `%`, and `_` in `InventoryRepository` search queries with `ESCAPE '\'`.

3. **`SEC-007` (LOW) — Constant-Time Login Failure Path**
   - Perform a dummy `PasswordUtil.verifyPassword` check when a username/email is not found in `UserRepository.authenticate`.

4. **`SEC-010` (LOW) — Overflow-Safe Token Expiration Calculation**
   - Use `Math.addExact(issuedAt, ttlSeconds)` and cap `API_TOKEN_TTL_SECONDS` in `TokenService` / `ApiServer`.

5. **`SEC-011` (LOW) — Strict Database TLS Verification**
   - Configure `DB_SSLMODE=verify-full` with the Supabase CA certificate in production.

6. **`SEC-013`, `SEC-014`, `SEC-015` (INFORMATIONAL)**
   - Evaluate token revocation/refresh-token support (`SEC-013`), higher PBKDF2 iteration counts (`SEC-014`), and `BigDecimal` in `ReservationItem` (`SEC-015`).
