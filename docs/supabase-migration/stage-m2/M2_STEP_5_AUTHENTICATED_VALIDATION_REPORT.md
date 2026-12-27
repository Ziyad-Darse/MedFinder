# MedFinder — Stage M2 Step 5: Authenticated Production Validation Report

## 1. Test Date & Time (UTC)
- **Pre-Test Baseline Check:** `2026-12-24T12:54:11Z`
- **Authenticated Edge Function Validation:** `2026-12-24T12:54:30Z` – `2026-12-24T12:54:49Z`
- **Cleanup & Post-Test Baseline Verification:** `2026-12-24T12:55:10Z`

## 2. Pre-Test Production Baseline

| Table | Total Rows | Prototype / Estimated | Genuine / Non-Estimated |
| :--- | ---: | ---: | ---: |
| `users` | 172 | 170 | 2 |
| `customer_profiles` | 2 | — | 2 |
| `pharmacies` | 170 | 170 | 0 |
| `medicines` | 40 | — | — |
| `inventory` | 1,700 | 1,700 | 0 |
| `reservations` | 0 | — | — |
| `reservation_items` | 0 | — | — |

- Genuine customer accounts [REDACTED ACCOUNT IDS] verified present with `role = CUSTOMER`, `is_prototype = false`, `has_profile = true`.

## 3. Temporary Account Creation Results
- **Customer Account:** `POST /api/auth/register/customer` → `201 Created` (`user_id = [REDACTED]`, `username = [REDACTED TEST USERNAME]`, `role = CUSTOMER`, `is_prototype = false`).
- **Pharmacy Account:** `POST /api/auth/register/pharmacy` → `201 Created` (`user_id = [REDACTED]`, `username = [REDACTED TEST USERNAME]`, `pharmacy_id = [REDACTED]`, `role = PHARMACY`, `is_prototype = false`).
- Both accounts used strong locally generated random passwords and `.invalid` synthetic emails (never printed or logged).

## 4. Authentication Results
- `POST /api/auth/login` (Customer) → `200 OK` (`role = CUSTOMER`).
- `POST /api/auth/login` (Pharmacy) → `200 OK` (`role = PHARMACY`).
- `POST /api/auth/login` (Wrong password) → `401 Unauthorized`.
- Tampered Bearer token on `GET /api/reservations/customer` → `401 Unauthorized`.

## 5. Customer Route Results
- `GET /api/reservations/customer` → `200 OK` (`[]`).
- `GET /api/reservations/customer?customerId=[REDACTED]` → `200 OK` (`[]`, client-supplied `customerId` ignored; identity derived strictly from verified token).
- `GET /api/reservations/1` → `404 Not Found` (no reservations exist in production).
- *Note:* `GET /api/profile` is not an implemented route in MedFinder (confirmed in M2 Step 1 audit).

## 6. Pharmacy Route Results
- `GET /api/pharmacy/inventory` → `200 OK` (`[]`, only own empty inventory).
- `GET /api/pharmacy/inventory?pharmacyId=[REDACTED]` → `200 OK` (`[]`, client-supplied `pharmacyId` ignored).
- `GET /api/reservations/pharmacy` → `200 OK` (`[]`).
- `GET /api/reservations/1` → `404 Not Found`.

## 7. Ownership & Cross-Role Authorization Results
- Customer token on `GET /api/pharmacy/inventory` → `403 Forbidden`.
- Customer token on `GET /api/reservations/pharmacy` → `403 Forbidden`.
- Customer token on `POST /api/medicines/catalog` → `403 Forbidden`.
- Pharmacy token on `GET /api/reservations/customer` → `403 Forbidden`.

## 8. Post-Test Cleanup Results
- Verified `user_id IN ([REDACTED])` had `0` dependent reservations and `0` dependent inventory rows.
- Executed atomic transaction deleting strictly:
  - `DELETE FROM public.customer_profiles WHERE user_id = [REDACTED];` (`1` row)
  - `DELETE FROM public.pharmacies WHERE user_id = [REDACTED];` (`1` row)
  - `DELETE FROM public.users WHERE user_id IN ([REDACTED]);` (`2` rows)

## 9. Final Production Row Counts

| Table | Total Rows | Prototype / Estimated | Genuine / Non-Estimated |
| :--- | ---: | ---: | ---: |
| `users` | 172 | 170 | 2 |
| `customer_profiles` | 2 | — | 2 |
| `pharmacies` | 170 | 170 | 0 |
| `medicines` | 40 | — | — |
| `inventory` | 1,700 | 1,700 | 0 |
| `reservations` | 0 | — | — |
| `reservation_items` | 0 | — | — |

- Genuine customer accounts [REDACTED ACCOUNT IDS] remain intact (`role = CUSTOMER`, `is_prototype = false`, `has_profile = true`).

## 10. Confirmation of No Reservation or Inventory Changes
- Confirmed: `0` reservations, `0` reservation items, `1,700` inventory rows, `40` medicines, `170` prototype pharmacies — zero pre-existing records were modified.

## 11. Failures or Unverified Routes
- **Failures:** None (`0`).
- **Write Routes Intentionally Excluded by Step 5 Safety Rules:** Production `POST /api/reservations`, `PATCH /api/reservations/{id}/approve|reject|cancel`, `POST /api/medicines/catalog` (success path), and `POST/PATCH/DELETE /api/pharmacy/inventory` were intentionally not executed against production (already validated against real PostgreSQL 17.12 in M2 Step 3).

## 12. Render & Mobile Status Confirmation
- **Render Backend:** Remains active and unmodified.
- **Mobile App (`mobile/src/services/apiConfig.ts`):** Still points to `https://medfinder-api1.onrender.com` (unmodified).

---

**Final Verdict:** **`AUTHENTICATED VALIDATION PASSED`**

Stopping here and awaiting your review before any mobile cutover.
