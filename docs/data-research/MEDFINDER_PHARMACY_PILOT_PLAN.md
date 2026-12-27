# MedFinder — Single-Pharmacy Pilot Plan

**Scope:** 1–2 week pilot with **one** participating Addis Ababa pharmacy branch.

---

## 1. Pilot Objectives

1. Validate that real pharmacy staff can register, list medicines, and update prices and stock quantities using the MedFinder mobile app.
2. Verify that customers can search for those medicines, view accurate availability/prices, and submit reservation requests end-to-end.
3. Measure how long routine stock/price updates take for staff and gather practical usability feedback before onboarding additional branches.

---

## 2. Responsibilities & Prerequisites

### What the Pilot Pharmacy Provides
- One designated staff member / manager for the pilot.
- Completed [PHARMACY_ONBOARDING_INFORMATION.md](./PHARMACY_ONBOARDING_INFORMATION.md) form with authorized public business details and **10–25** medicines (name, generic/strength/dosage form, selling price, and initial stock quantity).
- A 10–15 minute onboarding session and brief feedback at the end of the pilot.

### What the MedFinder Team Configures
- Java `ApiServer` running against the Supabase PostgreSQL database (`GET /api/health` returning `UP`).
- Expo Go / Android test environment configured to reach the backend (`EXPO_PUBLIC_API_URL`).
- Clear separation between pilot records and any internal test accounts.

---

## 3. Step-by-Step Pilot Execution

### Step 1 — Pharmacy Account Registration
- On the MedFinder app, the pharmacy representative opens **Sign In / Register -> Pharmacy -> Register Pharmacy** (`PharmacyRegisterScreen`).
- They enter their chosen `Username`, private `Login Email`, `Password` (entered privately by the representative), `Pharmacy Name`, `Address`, `Phone Number`, `Public Contact Email`, and `Opening Hours`.
- Upon submission, the backend creates the `users` (`PHARMACY` role) and `pharmacies` records atomically and opens **Pharmacy Dashboard**.

### Step 2 — Adding Medicines & Initial Inventory
- From **Pharmacy Dashboard -> Inventory Overview -> + Add Medicine to Inventory**, staff search the shared catalog (`MedicineCatalogScreen`).
- If a medicine already exists in `medicines`, they select it and enter `Selling Price` and `Initial Stock Quantity` (`AddInventoryScreen`).
- If it is not yet in the catalog, they create it via **+ Create New Medicine** (`CreateMedicineScreen`, including `Category` such as `Painkiller`, `Antibiotic`, `Vitamin`, `Antihistamine`, or `Other`) and then add its price and stock.

### Step 3 — Updating Stock and Prices
- From **Pharmacy Inventory**, staff tap **Update Price** (`EditInventoryPriceScreen`) or **Update Stock** (`EditInventoryStockScreen`, which sets the exact new available quantity).
- Staff also test **Remove** on a test item to confirm it removes only the pharmacy's inventory row without deleting the shared catalog entry.

### Step 4 — Customer Search Testing
- Using a separate `CUSTOMER` test account, MedFinder team members (and/or invited test users) search for the pharmacy's listed medicines by name and category, toggle **In-stock only**, and verify **Compare Prices** displays the correct pharmacy name, address, phone, price, and stock count.

### Step 5 — Reservation Workflow Testing
- The customer account submits at least **3 test reservations** (`ReservationFormScreen`):
  1. One reservation **Approved** by the pharmacy (`PharmacyReservationDetailsScreen` -> **Approve Reservation**), verifying stock deducts atomically in **Pharmacy Inventory**.
  2. One reservation **Rejected** by the pharmacy (**Reject Reservation**), verifying stock stays unchanged.
  3. One `PENDING` reservation **Cancelled** by the customer (`CustomerReservationsScreen` -> **Cancel Reservation**), verifying stock stays unchanged.

### Step 6 — Feedback Collection
- Conduct a short 10-minute wrap-up interview (or checklist) with pharmacy staff covering:
  - Ease of adding medicines and updating stock/prices.
  - Clarity of incoming reservation notifications and approval/rejection screens.
  - Missing features needed for daily operations (e.g., barcode/CSV bulk import, distance/directions).

---

## 4. Proposed Pilot Goals & Success Indicators

*(Note: All targets below are **proposed pilot goals** for evaluation, not achieved results.)*

| Indicator | How Measured | Proposed Pilot Goal |
|---|---|---|
| Medicines listed | Count of active `inventory` rows for the pilot pharmacy | **10–25** medicines |
| Current stock accuracy | % of listed items checked/confirmed by staff during the pilot | **>= 90%** |
| Customer search success | Successful searches returning expected pharmacy, price, and stock | **100%** of listed test queries |
| Reservation lifecycle tests | End-to-end Approve, Reject, and Cancel flows verified | **>= 3** completed test reservations (1 each) |
| Staff update time | Timed observation of updating price or stock for 1 item | **< 1 minute** per item |
| Qualitative feedback | Post-pilot feedback notes from pharmacy staff & test customers | Documented list of top 3–5 UX improvements |
