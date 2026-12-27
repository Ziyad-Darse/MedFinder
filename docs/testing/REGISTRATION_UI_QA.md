# Registration UI QA Plan

> **Status:** Automated validation tests are **PASS**. Dedicated on-device UI tap-through against non-production credentials remains **NOT TESTED** in this release cycle. Do not run test registrations against production Supabase.

## Automated Coverage (Executed)
- `mobile/src/utils/authValidation.test.mjs` (`node --test`):
  - Parity between `AUTH_LIMITS` and `supabase/functions/medfinder-api/router.ts` constants.
  - Required fields, whitespace/tab/newline trimming, Unicode text, exact `maxLength` and `maxLength + 1` boundaries.
  - Email format and `EMAIL_MAX` checks.
  - Login vs. registration password rules (`min = 8`, `max = 128`).
- `supabase/functions/medfinder-api/index.test.ts` (`deno test`):
  - Mocked `POST /api/auth/register/customer` and `POST /api/auth/register/pharmacy` validation, duplicate (`409`), and PBKDF2 hashing checks.

## Manual UI Test Cases (Local Demo / Staging Only)
1. **Customer Registration (`CustomerRegisterScreen`)**
   - Empty submit shows field-level errors without calling the network.
   - Invalid email shows `"Enter a valid email."`.
   - Password shorter than 8 characters is blocked client-side.
   - Show/Hide password toggle updates `accessibilityLabel` correctly.
   - Valid submission against local/staging backend creates a `CUSTOMER` session and routes to `CustomerDashboard`.
2. **Pharmacy Registration (`PharmacyRegisterScreen`)**
   - Verify distinct `Login Email` vs. public `Contact Email` fields.
   - Over-limit phone (`> 20`), opening hours (`> 100`), or address (`> 255`) are rejected.
   - Confirm disclaimer/limitation: coordinates (`latitude`/`longitude`) are not captured during registration, so new pharmacies will have `NULL` coordinates until added later.
3. **Duplicate Account (`409`)**
   - Re-registering an existing username or email shows a clear error banner without crashing.
