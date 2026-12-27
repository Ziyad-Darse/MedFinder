# MedFinder Stage M1 — Database & RPC Test Plan

All tests must run against a **staging/test database** or **isolated synthetic test records** (cleaned up via atomic transaction rollback or `TestDatabaseSupport` so genuine users and the `170/40/1,700` prototype baseline remain untouched).

---

## 1. Authentication & Prototype Isolation Tests
1. **Customer & Pharmacy Registration:** Call `rpc_register_customer` and `rpc_register_pharmacy`; verify rows created in `users` + `customer_profiles`/`pharmacies` with matching `role`.
2. **Duplicate Username / Email:** Attempt duplicate registration (including different casing, e.g., `Abebe` vs `abebe`); verify SQLSTATE `23505` (mapped to HTTP `409 Conflict`).
3. **PBKDF2 Compatibility:** Verify Edge Function `crypto.subtle` PBKDF2 (`120,000` iterations) verifies hashes created by Java `PasswordUtil`, and vice versa.
4. **Prototype Account Block:** Attempt login against any `is_prototype = TRUE` user; verify unconditional rejection (`401 Unauthorized`).

## 2. RLS & Privilege Tests
5. **Anon Direct Table Access Blocked:** Issue `GET /rest/v1/users` and `GET /rest/v1/reservations` with only the public `anon` key; verify empty/permission-denied (`401`/`403` from PostgREST) after RLS + `REVOKE`.
6. **Anon RPC Execution Blocked:** Attempt `POST /rest/v1/rpc/rpc_approve_reservation` with `anon` key; verify `401`/`403` (`REVOKE EXECUTE`).
7. **Java JDBC Compatibility:** Run existing `.\mvnw.cmd test` (`42/42`) after enabling RLS to verify `postgres` (`rolbypassrls = true`) continues working normally.

## 3. Reservation & Concurrency Tests
8. **Create Reservation & Duplicate Medicine Merging:** Call `rpc_create_reservation` with `[{"medicineId": M, "quantity": 2}, {"medicineId": M, "quantity": 3}]`; verify single `reservation_items` row with `quantity = 5` and `unit_price` equal to current `inventory.price`.
9. **Ownership & Role Enforcement:**
   - Customer B attempts `rpc_cancel_reservation` on Customer A's reservation -> `42501` (`403`).
   - Pharmacy B attempts `rpc_approve_reservation` / `rpc_reject_reservation` on Pharmacy A's reservation -> `42501` (`403`).
10. **Invalid Status Transitions:** Attempt approve, reject, or cancel on an already `APPROVED` / `REJECTED` / `CANCELLED` reservation -> `P0001` (`409`).
11. **Approval (Sufficient vs. Insufficient Stock):**
    - Sufficient stock (`qty = 5`, `available = 10`) -> `status = 'APPROVED'`, `available = 5`.
    - Multi-item reservation where item 1 succeeds (`2 <= 10`) and item 2 fails (`5 > 1`) -> full rollback; item 1 stock stays `10`, status stays `PENDING`.
12. **Concurrent Approval Race:** Launch two parallel `rpc_approve_reservation` transactions for two `PENDING` reservations each requesting `3` units when `available = 4`; verify exactly one succeeds (`available = 1`) and the second rolls back cleanly without negative stock or deadlock.

## 4. Nearby Search & Prototype Flags Tests
13. **Haversine Distance & Radius:** Call `rpc_search_nearby_medicines('Amoxicillin', 8.99, 38.78, 10)`; verify ascending `distance_km`, secondary `price ASC`, exclusion of `NULL` coordinate pharmacies, exclusion of `quantity_available = 0`, and accurate `is_prototype` / `is_estimated` flags.
14. **Invalid Coordinates / Radius / Wildcard Strings:** Pass `lat = 91`, `lat = 'NaN'`, `lon = 181`, `radiusKm = 0` -> verify SQLSTATE `22023` (`400 Bad Request`). Pass search strings containing `%` and `_` -> verify literal substring matching (`STRPOS`) rather than wildcard matching.
15. **Oversized & Malformed Reservation Items:** Pass `quantity = 0`, `quantity = -1`, non-integer values, or duplicate `medicineId`s summing above `2147483647` to `rpc_create_reservation` -> verify clean `22023` rejection with zero partial inserts.
