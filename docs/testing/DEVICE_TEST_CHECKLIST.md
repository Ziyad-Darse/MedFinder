# Physical Android Device Test Checklist

Use this checklist before presenting or shipping a new preview APK (`com.medfinder.mobile`) or local demo build (`MedFinder Demo`). Mark each row honestly as **PASS**, **FAIL**, or **NOT TESTED**.

## Environment Setup
- [ ] Record APK build ID, commit SHA, Android version, and device model.
- [ ] Confirm test account is non-production or approved demo data.
- [ ] Confirm launcher icon displays **`MedFinder`** (or **`MedFinder Demo`** for local demo).

## Customer Flow
- [ ] Welcome screen buttons have clear labels and open Account Type / Browse as Customer.
- [ ] Category search (`Painkiller`, `Antibiotic`, `Vitamin`, `Antihistamine`, `Other`).
- [ ] **Find Nearby Pharmacies**: verify GPS permission prompt, `5 km` / `10 km` / `25 km` radius switching reuses cached GPS (`Refresh GPS` forces a new fix), and **`In-stock only`** switch is visually disabled with `"Always on in nearby mode"`.
- [ ] Prototype result cards display **Estimated price & estimated stock (prototype data)** plus the verification disclaimer subtext.
- [ ] **Get Directions** opens Google Maps with pharmacy coordinates.
- [ ] **Reserve Medicine**: verify long medicine names (e.g., `Acetylsalicylic Acid (Low-Dose Aspirin) 81 mg`) wrap cleanly inside **Confirmation Summary** without clipping.
- [ ] **My Reservations**: verify horizontal scroll indicator and **`Cancelled`** filter chip right padding.
- [ ] Airplane Mode test: verify amber `"Connection issue"` `ErrorBanner` appears cleanly and retry recovers once back online.

## Pharmacy Flow (Local Demo / Approved Non-Production Account Only)
- [ ] Pharmacy login and dashboard pending count badge.
- [ ] **Inventory Overview**: loading spinner, `"Clear Filter"` empty state, `"Retry"` on offline error.
- [ ] Add medicine, update price, update exact stock, remove item.
- [ ] Approve/reject reservation and confirm stock deduction.

## Accessibility Spot Check
- [ ] TalkBack reads button titles and busy/disabled states on `PrimaryButton`.
- [ ] TalkBack reads field labels on `FormInput` and Show/Hide password toggle.
- [ ] `ErrorBanner` announces errors via `alert` role / live region.
