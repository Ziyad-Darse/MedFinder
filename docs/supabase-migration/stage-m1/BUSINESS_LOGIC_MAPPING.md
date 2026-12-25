# MedFinder Stage M1 — Java Business Logic Mapping

This document maps the exact Java backend behavior (`AuthService`, `SearchService`, `InventoryService`, `ReservationService`, and repositories) that must be preserved when migrating to Supabase Edge Functions + PostgreSQL RPCs.

---

## 1. Authentication & Passwords
- **Password Hashing (`PasswordUtil.java`):**
  - Algorithm: `PBKDF2WithHmacSHA256`, `120,000` iterations, `16`-byte `SecureRandom` salt, `256`-bit derived key.
  - Stored format: `pbkdf2_sha256$120000$<base64Salt>$<base64Hash>`.
  - Verification: constant-time comparison (`MessageDigest.isEqual`).
  - Password minimum length: `>= 8` characters at registration (`AuthService`).
- **Login (`UserRepository.authenticate`):**
  - Matches `LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?)`.
  - **Prototype restriction:** Unconditionally rejects any user where `is_prototype = TRUE` (`return null` -> `401 Unauthorized`).
  - Returns safe user fields (`userId`, `username`, `email`, `role`) — never `password_hash`.
- **Tokens (`TokenService.java`):**
  - Stateless HMAC-SHA256 signed token containing `userId`, `role` (`CUSTOMER` or `PHARMACY` only), `issuedAt`, and `expiresAt` (default TTL `3600s`).
  - Rejects blank/unsupported roles, expired tokens, and future `issuedAt` timestamps (`401`).

---

## 2. Customer & Pharmacy Registration
- **Customer (`CustomerRepository.createCustomer`):**
  - Single transaction: inserts `users` (`role = 'CUSTOMER'`) and `customer_profiles` (`user_id`, `role = 'CUSTOMER'`, `phone_number`, `address`).
  - Duplicate `username` or `email` (case-insensitive) raises SQLSTATE `23505` -> HTTP `409 Conflict`.
- **Pharmacy (`PharmacyRepository.createPharmacy`):**
  - Single transaction: inserts `users` (`role = 'PHARMACY'`) and `pharmacies` (`user_id`, `role = 'PHARMACY'`, `pharmacy_name`, `address`, `phone_number`, `email` [public contact email], `opening_hours`).
  - Duplicate `username` or `loginEmail` raises SQLSTATE `23505` -> HTTP `409 Conflict`.

---

## 3. Medicine Search & Nearby Search (`InventoryRepository`, `SearchService`, `SearchController`)
- Public `GET` endpoints (no auth required):
  - `/search`: `LOWER(m.medicine_name) LIKE LOWER('%q%')` (all stock levels, ordered by `price ASC, pharmacy_name ASC`).
  - `/category`: `LOWER(m.category) = LOWER(category)` (all stock levels).
  - `/available`: `i.quantity_available > 0 AND LOWER(m.medicine_name) LIKE LOWER('%q%')`.
  - `/compare`: `i.quantity_available > 0 AND LOWER(TRIM(m.medicine_name)) = LOWER(name)`.
  - `/nearby`:
    - **Coordinate mode (`lat`, `lon`, optional `radiusKm > 0`):** validates `lat ∈ [-90, 90]`, `lon ∈ [-180, 180]`, `radiusKm > 0` (`400` on invalid). Excludes `quantity_available <= 0` and `p.latitude IS NULL OR p.longitude IS NULL`. Calculates Haversine distance (Earth radius `6371.0` km), excludes `distanceKm > radiusKm`, and sorts by `distanceKm ASC, price ASC, pharmacy_name ASC`.
    - **Address fallback (`address`):** `i.quantity_available > 0 AND LOWER(m.medicine_name) LIKE LOWER(?) AND LOWER(p.address) LIKE LOWER(?)`.
- Every search result returns `latitude`, `longitude`, `distanceKm` (when coordinate-based), `isPrototype`, and `isEstimated`.

---

## 4. Pharmacy Catalog & Inventory (`InventoryService`, `InventoryController`)
- `GET /api/medicines/catalog`: public partial `LIKE` search on `medicines.medicine_name`.
- `POST /api/medicines/catalog`: `PHARMACY` role only; inserts into shared `medicines` table.
- `GET /api/pharmacy/inventory`: `PHARMACY` role only; derives `pharmacy_id` from `pharmacies.user_id = auth.userId`.
- `POST /api/pharmacy/inventory`: `PHARMACY` role only; rejects duplicate `(pharmacy_id, medicine_id)` (`409`), validates `price >= 0` and `quantityAvailable >= 0`.
- `PATCH .../price`: sets exact `price >= 0` for `(pharmacy_id, medicine_id)` (`404` if missing).
- `PATCH .../stock`: sets **exact** `quantity_available >= 0` (not an increment).
- `DELETE .../{medicineId}`: deletes only that pharmacy's row in `inventory`, leaving `medicines` intact.

---

## 5. Reservations & Atomic Stock Deduction (`ReservationRepository`)
- **Create (`createReservation`):**
  - `CUSTOMER` role only; `customer_id` derived from verified Bearer token (never client body).
  - Merges duplicate `medicineId`s (overflow-checked with `Math.addExact`), verifies each medicine is stocked by `pharmacy_id`, snapshots `inventory.price` into `reservation_items.unit_price`, and inserts `reservations` (`PENDING`) + `reservation_items` atomically.
- **Cancel (`cancelReservation`):**
  - `CUSTOMER` role only; locks reservation `FOR UPDATE`, verifies `customer_id` ownership and `status = 'PENDING'`, updates to `'CANCELLED'`.
- **Reject (`rejectReservation`):**
  - `PHARMACY` role only; locks reservation `FOR UPDATE`, verifies `pharmacy_id` ownership and `status = 'PENDING'`, updates to `'REJECTED'`.
- **Approve (`approveReservation`):**
  - `PHARMACY` role only; inside one transaction:
    1. Locks `reservations` row `FOR UPDATE`, checks `pharmacy_id` ownership and `status = 'PENDING'`.
    2. Loads `reservation_items` `ORDER BY medicine_id ASC` (deadlock prevention).
    3. Locks each `inventory` row `FOR UPDATE` in ascending `medicine_id` order and verifies `quantity_available >= quantity`.
    4. Deducts `quantity_available = quantity_available - quantity`, sets `reservations.status = 'APPROVED'`, and commits; rolls back everything if any item fails.
