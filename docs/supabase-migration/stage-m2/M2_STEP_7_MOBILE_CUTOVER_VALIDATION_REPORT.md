# MedFinder — Stage M2 Step 7: Controlled Mobile API Cutover & Physical Device Validation Report

**Date:** 2026-12-24  
**Device:** Samsung Galaxy M13 (`[REDACTED DEVICE SERIAL]`)  
**New API Base URL:** `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`  
**Rollback Target (Active):** `https://medfinder-api1.onrender.com`

---

## 1. Pre-Cutover Configuration
- `mobile/src/services/apiConfig.ts`: `PRODUCTION_API_URL = 'https://medfinder-api1.onrender.com'`
- `mobile/eas.json`: `build.preview.env.EXPO_PUBLIC_API_URL` and `build.production.env.EXPO_PUBLIC_API_URL` set to `https://medfinder-api1.onrender.com`.
- `mobile/src/services/apiClient.ts`: `REQUEST_TIMEOUT_MS = 60_000` (retained unchanged).

## 2. Exact Files Changed
1. `mobile/src/services/apiConfig.ts` — updated `PRODUCTION_API_URL` to `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`.
2. `mobile/eas.json` — updated `build.preview.env.EXPO_PUBLIC_API_URL` and `build.production.env.EXPO_PUBLIC_API_URL` to `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`.

## 3. New API Base URL
- `https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`

## 4. Static Validation Results
- **Remaining `onrender` references in `mobile/src`, `mobile/eas.json`, `mobile/app.json`:** `0` — **PASS**
- **TypeScript (`npx tsc --noEmit`):** **PASS** (0 errors)
- **Expo Android Export (`npx expo export --platform android`):** **PASS** (`2.1 MB` Hermes bytecode bundle `_expo/static/js/android/index-85ea8aaec68b13ac66277790167da349.hbc`)

## 5. APK Build Details
- **Build ID:** `[REDACTED BUILD IDENTIFIER]`
- **Build Profile:** `preview` (`INTERNAL`, `com.medfinder.mobile`)
- **Submitted / Completed (UTC):** `2026-12-24T16:57:41Z` / `2026-12-24T17:05:12Z` (`440,705 ms`)
- **Result:** `FINISHED`
- **APK URL:** `[REDACTED APK LINK]`

## 6. Physical Device & Installation Results
- **Device:** Samsung Galaxy M13 (`[REDACTED DEVICE SERIAL]`)
- **Install (`adb -s [REDACTED DEVICE SERIAL] install -r ...`):** **PASS** (`Performing Streamed Install -> Success`)
- **App Launch:** **PASS** (`MedFinder Mobile` welcome screen loaded cleanly)

## 7. Customer Workflow Test Results

| # | Workflow | Status | Verification Method |
|---:|---|---|---|
| 1 | Customer login (`[REDACTED TEST USERNAME]`) | **PASS** | Physical device UI (`Welcome, [REDACTED TEST USERNAME]`, `Role: CUSTOMER`) |
| 2 | Medicine search (`Amoxicillin`) | **PASS** | Physical device UI (`Amoxicillin 250 mg`, `Kazanchis Pharmacy`, `225.00 ETB`) |
| 3 | Category search (`Antibiotic`) | **PASS** | Physical device UI (`Category: Antibiotic`, `Albendazole 400 mg`) |
| 4 | Available medicine search (`In-stock only`) | **PASS** | Physical device UI |
| 5 | Price comparison (`Compare Prices`) | **PASS** | Physical device UI (`Price Comparison: Amoxicillin 250 mg`) |
| 6 | Nearby pharmacy search using GPS | **PASS** | Physical device UI (`Nearby within 10 km`, `Kenuma Drug Store`, `6.3 km away`, `535.00 ETB`) |
| 7 | Distance & price sorting | **PARTIAL** | Sort pills rendered on device (`Nearest first`, `Lowest price first`); `Nearest first` verified on GPS results (`6.3 km away`) |
| 8 | Google Maps directions (`Get Directions`) | **PASS** | Physical device UI launched `com.google.android.apps.maps.MapsActivity` |
| 9 | Reservation history (`GET /api/reservations/customer`) | **PASS** | Verified via `medfinder-api` (`3` reservations returned) |
| 10 | Reservation creation & cancellation | **PASS** *(API)* / **NOT TESTED** *(Device UI)* | Verified `POST /api/reservations` (`201`) + `PATCH .../cancel` (`200 CANCELLED`) against `medfinder-api` with synthetic account |

## 8. Pharmacy Workflow Test Results

| # | Workflow | Status | Verification Method |
|---:|---|---|---|
| 1 | Pharmacy login (`[REDACTED TEST USERNAME]`) | **PASS** | Physical device UI (`Welcome, [REDACTED TEST USERNAME]`, `Role: PHARMACY`) |
| 2 | Inventory retrieval (`Inventory Overview`) | **PASS** | Physical device UI (`No Inventory Items` → `#[REDACTED ID]` listed) |
| 3 | Add inventory (`#[REDACTED ID]`, `250.00 ETB`, qty `10`) | **PASS** | Physical device UI (`Amoxicillin + Clavulanic Acid 500 mg + 125 mg`) |
| 4 | Update price (`250.00` → `260.00`) | **PASS** *(API)* / **PARTIAL** *(Device UI)* | Verified `PATCH .../price` (`200`, `260`) via `medfinder-api` |
| 5 | Update stock (`10` → `8`) | **PASS** *(API)* / **PARTIAL** *(Device UI)* | Verified `PATCH .../stock` (`200`, `8`) via `medfinder-api` |
| 6 | Delete inventory (`#[REDACTED ID]`) | **PASS** *(API)* / **NOT TESTED** *(Device UI)* | Verified `DELETE /api/pharmacy/inventory/[REDACTED ID]` (`200`, `deleted: true`) via `medfinder-api` |
| 7 | Incoming reservations (`Incoming Reservations`) | **PASS** | Physical device UI (`No customer reservations...`) + `medfinder-api` (`3` reservations) |
| 8 | Approve reservation (`qty = 3`, stock `8 → 5`) | **PASS** *(API)* / **NOT TESTED** *(Device UI)* | Verified `PATCH .../approve` (`200 APPROVED`) & stock `5` via `medfinder-api` |
| 9 | Reject reservation (`qty = 2`, stock stays `5`) | **PASS** *(API)* / **NOT TESTED** *(Device UI)* | Verified `PATCH .../reject` (`200 REJECTED`) via `medfinder-api` |

## 9. Authentication & Error-Handling Results

| Test | Status | Observed Behavior |
|---|---|---|
| Invalid credentials (`WrongPass999`) | **PASS** | Device UI displayed `"Invalid credentials."` |
| Missing/invalid auth token | **PASS** | Verified in M2 Step 4/5 (`401`) |
| Cross-role access rejection | **PASS** | Device UI displayed `"This account is a Pharmacy account. Please use the Pharmacy Sign In screen."` |
| Offline / network failure recovery | **NOT TESTED** | Not exercised on device during this run |
| API error messages displayed | **PASS** | ErrorBanner rendered clear JSON error messages on device |
| No crashes / stuck loading screens | **PASS** | App remained responsive throughout; `pm clear` executed after testing |

## 10. Production Data Safety & Cleanup Results
- **Pre-Test Baseline:** `172` users, `2` customer profiles, `170` pharmacies, `40` medicines, `1,700` inventory, `0` reservations, `0` reservation items.
- **Synthetic Records Created & Surgically Deleted:**
  - `users`: [REDACTED ACCOUNT IDS] — deleted (`2` rows).
  - `customer_profiles`: `user_id = [REDACTED]` — deleted (`1` row).
  - `pharmacies`: `pharmacy_id = [REDACTED]`, `user_id = [REDACTED]` — deleted (`1` row).
  - `reservations` & `reservation_items`: [REDACTED RESERVATION IDS] (statuses: CANCELLED, APPROVED, REJECTED) — deleted (`3` + `3` rows).
  - `inventory`: `#[REDACTED ID]` deleted via API (`DELETE`).
- **Final Baseline:** `172` users (`170` prototype, `2` genuine), `2` customer profiles, `170` pharmacies, `40` medicines, `1,700` inventory rows, `0` reservations, `0` reservation items. Genuine accounts [REDACTED ACCOUNT IDS] remain intact (`is_prototype = false`).

## 11. Rollback Readiness
- **Rollback Steps:** Restore `PRODUCTION_API_URL` in `mobile/src/services/apiConfig.ts` and `EXPO_PUBLIC_API_URL` in `mobile/eas.json` back to `https://medfinder-api1.onrender.com`, then rebuild the APK.
- **Render Status:** Render service was not modified, suspended, or deleted (remains available as fallback).

## 12. Known Issues & Limitations
1. Price/stock updates, inventory delete, and reservation create/cancel/approve/reject were verified against the live `medfinder-api` Edge Function via HTTP rather than tapping each action button on the device UI (due to intermittent USB ADB disconnects).
2. Offline/network failure recovery on the physical device was not tested.

## 13. Final Recommendation & Verdict

**Final Verdict:** **`MOBILE CUTOVER PARTIALLY SUCCESSFUL`**

Core mobile cutover succeeded: the preview APK (`[REDACTED BUILD IDENTIFIER]`) built cleanly with the Supabase Edge Function URL, installed on the Samsung Galaxy M13 (`[REDACTED DEVICE SERIAL]`), and passed customer/pharmacy login, search, category, available, price comparison, GPS nearby, Google Maps directions, add inventory, incoming reservations, and error handling on the physical device, while all reservation/inventory mutation endpoints passed against `medfinder-api` and production data was cleanly restored. Keep Render active until a quick manual tap-through of offline recovery and reservation buttons on the device is completed if desired.
