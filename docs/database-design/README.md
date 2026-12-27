# MedFinder PostgreSQL Database Design (Stage 3)

This document describes the PostgreSQL 17 schema in [schema.sql](schema.sql) for the **MedFinder** application.

---

## 1. Tables and Purpose

| Table | Purpose |
| :--- | :--- |
| `users` | Stores common authentication and account fields (`user_id`, `username`, `email`, `password_hash`, `role`, `created_at`). Enforces case-insensitive uniqueness on `username` and `email`. |
| `customer_profiles` | One-to-one extension of `users` for `CUSTOMER` accounts, storing `phone_number` and `address`. |
| `pharmacies` | Stores pharmacy profile and public contact details (`pharmacy_name`, `address`, `phone_number`, `email`, `opening_hours`), linked one-to-one to a `PHARMACY` user via `user_id`. |
| `medicines` | Shared catalog of medicines (`medicine_name`, `description`, `category`, `manufacturer`) without pharmacy-specific pricing or stock. |
| `inventory` | Join/stock table connecting `pharmacies` and `medicines`. Stores each pharmacy's `price`, `quantity_available`, and `updated_at`. |
| `reservations` | Stores customer medicine reservation requests directed to a specific pharmacy, tracking `status` (`PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`) and timestamps. |
| `reservation_items` | Line items inside a reservation (`medicine_id`, `quantity`, `unit_price`), preserving the price at the time the reservation was placed. |

### Distinction Between `users.email` and `pharmacies.email`
- `users.email` is the **private account login email** used for authentication and is case-insensitively unique across all users.
- `pharmacies.email` is the **public contact email** displayed to customers searching for a pharmacy (for example, `contact@citycare.com`). Keeping them separate allows a pharmacy owner to log in with their personal/admin email while publishing a public support email.

---

## 2. Primary, Foreign Key, and Account-Role Enforcement

### Declarative Role Enforcement (No Triggers Required)
- `users` defines `CONSTRAINT uq_users_id_role UNIQUE (user_id, role)`.
- `customer_profiles` includes `role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER' CHECK (role = 'CUSTOMER')` and `FOREIGN KEY (user_id, role) REFERENCES users(user_id, role) ON DELETE CASCADE`.
  - A `PHARMACY` user cannot have a `customer_profiles` row because `(user_id, 'CUSTOMER')` does not exist in `users`.
- `pharmacies` includes `role VARCHAR(20) NOT NULL DEFAULT 'PHARMACY' CHECK (role = 'PHARMACY')` and `FOREIGN KEY (user_id, role) REFERENCES users(user_id, role) ON DELETE CASCADE`.
  - A `CUSTOMER` user cannot own a `pharmacies` row because `(user_id, 'PHARMACY')` does not exist in `users`.
- **Same-transaction compatibility:** Inserting into `users` first and then into `customer_profiles` or `pharmacies` within the same transaction satisfies the composite foreign key immediately without deferred triggers.

### Other Foreign Keys & `ON DELETE` Behavior
- `inventory.pharmacy_id` → `pharmacies.pharmacy_id` (`ON DELETE CASCADE`): deleting a pharmacy removes its inventory rows.
- `inventory.medicine_id` → `medicines.medicine_id` (`ON DELETE RESTRICT`): prevents deleting a medicine from the catalog while any pharmacy stocks it.
- `reservations.customer_id` → `customer_profiles.user_id` (`ON DELETE RESTRICT`): preserves reservation history.
- `reservations.pharmacy_id` → `pharmacies.pharmacy_id` (`ON DELETE RESTRICT`): preserves reservation history.
- `reservation_items.reservation_id` → `reservations.reservation_id` (`ON DELETE CASCADE`): deleting a reservation removes its line items.
- `reservation_items.medicine_id` → `medicines.medicine_id` (`ON DELETE RESTRICT`): prevents deleting medicines referenced by existing reservations.

---

## 3. Mapping Between Java Classes and Database Tables

| Java Class | Database Table(s) | Notes |
| :--- | :--- | :--- |
| `User` | `users` | Maps `userId`, `username`, `email`, `role`. `password` in Stage 1 becomes `password_hash` in the database (never plain text). |
| `Customer` | `users` + `customer_profiles` | `Customer extends User` in Java; in SQL this inheritance is modeled as a 1:1 `customer_profiles` table sharing `user_id`. |
| `Pharmacy` | `pharmacies` (+ `users`) | Maps `pharmacyId`, `pharmacyName`, `address`, `phoneNumber`, `email`, `openingHours`. Adds `user_id` for pharmacy account ownership. |
| `Medicine` | `medicines` + `inventory` | Stage 1 kept `price` and `quantityAvailable` inside `Medicine` for simplicity. In PostgreSQL, catalog fields live in `medicines` while pharmacy-specific `price` and `quantity_available` live in `inventory`. |
| `Reservation` | `reservations` | Maps `reservationId`, `customerId`, `pharmacyId`, `status` (`ReservationStatus` enum), `createdAt`, `updatedAt`. |
| `ReservationItem` | `reservation_items` | Maps `itemId`, `reservationId`, `medicineId`, `quantity`, and `price` (stored as `unit_price`). |
| `ReservationStatus` | `reservations.status` (`CHECK`) | Exact enum values: `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`. |
| `Search` | Queries `medicines`, `inventory`, `pharmacies` | Implemented in SQL using `JOIN` + `LOWER(...)` filtering + `ORDER BY inventory.price ASC`. |

---

## 4. Indexing & Search / Price Comparison Support

- **Medicine search by name / category:** `idx_medicines_name_lower` and `idx_medicines_category_lower` support case-insensitive searches (`WHERE LOWER(m.medicine_name) LIKE LOWER(?)`).
- **In-stock price comparison:** Joining `medicines m` → `inventory i` → `pharmacies p` with `WHERE LOWER(TRIM(m.medicine_name)) = LOWER(TRIM(?)) AND i.quantity_available > 0 ORDER BY i.price ASC` uses the partial index `idx_inventory_medicine_price` to return pharmacies sorted from lowest to highest price along with `pharmacy_name`, `address`, `phone_number`, `price`, and `quantity_available`.
- **No redundant indexes:** `uq_inventory_pharmacy_medicine (pharmacy_id, medicine_id)` already covers `pharmacy_id` queries, and `uq_reservation_items_res_med (reservation_id, medicine_id)` already covers `reservation_id` queries, so separate single-column indexes are omitted.

---

## 5. Safe Reservation Approval, Concurrency & Timestamp Handling

### Transaction & Row-Locking Rules (Enforced in Java)
Ordinary SQL constraints cannot validate multi-row business rules or prevent concurrent overselling. The Java/JDBC layer must approve reservations inside a transaction (`connection.setAutoCommit(false)`):

1. **Lock the reservation:** `SELECT status, pharmacy_id FROM reservations WHERE reservation_id = ? FOR UPDATE`. Confirm `status = 'PENDING'` and `pharmacy_id` matches the approving pharmacy.
2. **Lock the pharmacy's inventory rows (ordered by `medicine_id` to prevent deadlocks):**
   `SELECT medicine_id, quantity_available FROM inventory WHERE pharmacy_id = ? AND medicine_id IN (...) ORDER BY medicine_id FOR UPDATE`.
3. **Validate existence and stock:** Confirm every `reservation_items` medicine exists in that pharmacy's `inventory` and `quantity_available >= item.quantity`.
4. **Atomic update:**
   - Deduct stock: `UPDATE inventory SET quantity_available = quantity_available - ?, updated_at = NOW() WHERE pharmacy_id = ? AND medicine_id = ? AND quantity_available >= ?`
   - Approve reservation: `UPDATE reservations SET status = 'APPROVED', updated_at = NOW() WHERE reservation_id = ?`
5. **Commit or rollback:** Call `connection.commit()` only if all items succeed; otherwise call `connection.rollback()` so no stock or status changes are persisted.

### Additional Rules Enforced in Java
- **Price snapshot on creation:** Copy `inventory.price` into `reservation_items.unit_price` when creating a reservation so future price changes do not alter past reservations.
- **Valid status transitions:** Only `PENDING` reservations may transition to `APPROVED`, `REJECTED`, or `CANCELLED`.
- **`updated_at` maintenance (no triggers):** `updated_at` defaults to `NOW()` on `INSERT`, and Java DAO `UPDATE` queries explicitly set `updated_at = NOW()` whenever `inventory` or `reservations` rows are modified.
