# MedFinder — Quality Assurance Report

- **Date:** 2026-12-26
- **QA Contributor:** `Sisay-1234` (Quality Assurance and Testing)
- **Branch / Base:** `feature/testing-sisay` based on `origin/dev` (`2bf95310013908d36a0bcd7984c164b63408870e`)
- **Production Access:** None. No `.env` file or `DB_*` variables were configured in the test worktree. No production accounts, inventory, or reservations were created or modified, and no Edge Function deployment was performed.

---

## 1. Testing Scope

This QA pass executed all safe automated checks supported by the isolated local worktree on `origin/dev`, reviewed the current backend/Edge Function/mobile source code, and consolidated existing physical-device verification reports (`docs/supabase-migration/stage-m2/M2_STEP_7*`) while separating:

1. **Automated tests executed in this QA run**
2. **Historical physical-device evidence** (recorded in M2 Steps 7, 7A, and 7B)
3. **Unverified, partial, or not-implemented behavior**

---

## 2. Environment and Versions

| Component | Version / Detail |
|---|---|
| Operating System | Windows 10 (`amd64`, PowerShell 5.1) |
| Java (installed) | Oracle JDK `22.0.2` (`build 22.0.2+9-70`) |
| Java (`pom.xml` target) | Release `25` (`<maven.compiler.release>25</maven.compiler.release>`) |
| Maven Wrapper | Apache Maven `3.9.9` (`mvnw.cmd`) |
| Deno | `2.9.10` (`x86_64-pc-windows-msvc`, V8 `15.8.62.23-rusty`) |
| Node.js / npm | `v24.19.0` / `12.0.2` |
| Mobile TypeScript check | `tsc --noEmit -p tsconfig.json` (TypeScript `~6.0.3`, using existing local `mobile/node_modules`) |
| Database env in worktree | None (`.env` absent; `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` unset) |

---

## 3. Commands Executed and Results

| # | Command | Result | Details |
|---:|---|---|---|
| 1 | `deno test supabase/functions/medfinder-api/index.test.ts` | **PASS** (exit `0`) | `5 passed \| 0 failed` (`401ms`) |
| 2 | `tsc --noEmit -p tsconfig.json` *(in `mobile/`)* | **PASS** (exit `0`) | 0 TypeScript errors |
| 3 | `.\mvnw.cmd test-compile` | **FAIL** (exit `1`) | `Fatal error compiling: error: release version 25 not supported` (JDK `22.0.2` installed) |
| 4 | `.\mvnw.cmd "-Dmaven.compiler.release=22" test` | **PASS with skips** (exit `0`) | `Tests run: 42, Failures: 0, Errors: 0, Skipped: 10` (`BUILD SUCCESS`, `01:37 min`). 32 tests executed and passed; 10 database-dependent tests were skipped safely. |
| 5 | Mobile unit tests | **NOT CONFIGURED** | `mobile/package.json` on `origin/dev` defines only `start`, `android`, `ios`, and `web` scripts (no test runner). |

### Exact JUnit 5 Breakdown (Command #4)

| Test Class | Run | Passed | Skipped | Failures / Errors | Time |
|---|---:|---:|---:|---:|---:|
| `ApiExecutorTest` | 4 | 4 | 0 | 0 / 0 | `0.155 s` |
| `ApiIntegrationTest` | 1 | 0 | 1 | 0 / 0 | `0.080 s` |
| `ApiServerTest` | 7 | 6 | 1 | 0 / 0 | `86.48 s` |
| `AuthControllerTest` | 3 | 0 | 3 | 0 / 0 | `0.018 s` |
| `InventoryControllerTest` | 1 | 0 | 1 | 0 / 0 | `0.002 s` |
| `PrototypeSeedImporterTest` | 7 | 7 | 0 | 0 / 0 | `0.464 s` |
| `RateLimiterTest` | 5 | 5 | 0 | 0 / 0 | `0.017 s` |
| `ReservationControllerTest` | 2 | 0 | 2 | 0 / 0 | `0.007 s` |
| `SearchControllerTest` | 2 | 0 | 2 | 0 / 0 | `0.004 s` |
| `TokenServiceTest` | 10 | 10 | 0 | 0 / 0 | `1.180 s` |
| **Total** | **42** | **32** | **10** | **0 / 0** | **`01:37 min`** |

### Exact Deno Edge Function Tests Executed (Command #1)

1. `Auth: PBKDF2 hashing & verification parity + prototype/token checks` — **ok** (`88ms`)
2. `Router: Full 23-route, adapter, CORS, auth, and security end-to-end suite` — **ok** (`240ms`)
3. `PostgREST Wire Format: RPC calls, headers, and PgError mapping` — **ok** (`968µs`)
4. `Security: Oversized body (413), malformed JSON (400), client ID override prevention, no secret leaks` — **ok** (`1ms`)
5. `Request body size limit counts streamed bytes and preserves JSON handling` — **ok** (`60ms`)

*(Note: Historical evidence in `docs/supabase-migration/stage-m2/M2_STEP_10_GITHUB_INTEGRATION_REPORT.md` records `42/42` Maven tests passing when executed against a disposable local PostgreSQL 17 cluster with a Java 22 override; that disposable database was not recreated in this QA pass.)*

---

## 4. Workflow Verification Table

| Workflow | Automated Evidence (This QA Run) | Historical Physical-Device Evidence (M2 Reports) | Overall Status |
|---|---|---|---|
| **Customer registration** | Route covered by mocked Deno 23-route test; DB-backed JUnit `AuthControllerTest` skipped (no local test DB). | API endpoint `POST /api/auth/register/customer` passed in M2 Step 5 & 7B; dedicated on-device registration form tap-through not separately logged. | **Implemented; UI form not separately verified** |
| **Customer login** | Route & PBKDF2/HMAC parity covered in Deno tests (`pass`); `TokenServiceTest` (`10/10 pass`). | **PASS** on Samsung Galaxy M13 against hosted Edge Function (`M2_STEP_7`), including invalid credentials, cross-role `403`, and offline recovery (`M2_STEP_7A`). | **Verified working** |
| **Pharmacy registration** | Route covered by mocked Deno 23-route test; DB-backed JUnit skipped. | API endpoint `POST /api/auth/register/pharmacy` passed in M2 Step 5 & 7B; dedicated on-device form tap-through not separately logged. | **Implemented; UI form not separately verified** |
| **Pharmacy login** | Route & token tests passed in Deno & JUnit `TokenServiceTest`. | **PASS** on Samsung Galaxy M13 (`M2_STEP_7`). | **Verified working** |
| **Medicine search & categories** | Route tests passed in mocked Deno suite; `SearchControllerTest` skipped (no local DB). | **PASS** on Samsung Galaxy M13 (`M2_STEP_7`) for name search, category search, in-stock filter, and price comparison. | **Verified working** *(see `ilike` limitation below)* |
| **Nearby pharmacy search & directions** | Route & invalid-coordinate validation covered in Deno suite. | **PASS** on Samsung Galaxy M13 (`M2_STEP_7`) for GPS nearby search (`6.3 km away`), sorting chips, and Google Maps launch for geocoded prototype pharmacies. | **Verified working (prototype geocoded pharmacies only)** |
| **Pharmacy inventory management** | Route tests passed in mocked Deno suite; `InventoryControllerTest` skipped (no local DB). | **PASS** on Samsung Galaxy M13 (`M2_STEP_7B`): catalog select, add, update price, update exact stock, remove. `CreateMedicineScreen` UI not separately logged on-device in M2 Step 7B. | **Verified working** *(except `CreateMedicineScreen` UI log)* |
| **Reservation creation & cancellation** | Route tests passed in mocked Deno suite; `ReservationControllerTest` skipped (no local DB). | **PASS** on Samsung Galaxy M13 (`M2_STEP_7B`): create 3 reservations and cancel `PENDING` reservation. | **Verified working** |
| **Pharmacy reservation approval & rejection** | Route tests passed in mocked Deno suite; DB-backed JUnit skipped. | **PASS** on Samsung Galaxy M13 (`M2_STEP_7B`): approve and reject `PENDING` reservations. | **Verified working** |
| **Stock deduction & availability updates** | Contract covered by mocked Deno tests; real DB concurrency tested historically in M2 Step 3 (local PG 17). | **PASS** in `M2_STEP_7B`: approval of qty `2` deducted pharmacy stock `20 -> 18` in both UI and PostgreSQL. | **Verified working** |
| **Pharmacy profile & location management** | No profile edit or coordinate capture endpoint exists in `router.ts` or `rpc_register_pharmacy`. | `PharmacyProfileScreen` displays account fields only (`userId`, `username`, `email`, `role`). | **Partially implemented / Not implemented** |

---

## 5. Bugs and Limitations Found (on `origin/dev`)

1. **Java 25 vs. installed JDK 22 build mismatch (`BUILD FAILURE`):** Default `.\mvnw.cmd test-compile` fails on JDK `22.0.2` because `pom.xml` specifies `<maven.compiler.release>25</maven.compiler.release>`. Running with `"-Dmaven.compiler.release=22"` is required on JDK 22.
2. **Database-backed JUnit tests skipped without local DB:** 10 of 42 JUnit tests require a reachable PostgreSQL database and were skipped cleanly in this isolated run (`ApiIntegrationTest`, `ApiServerTest` ×1, `AuthControllerTest` ×3, `InventoryControllerTest` ×1, `ReservationControllerTest` ×2, `SearchControllerTest` ×2).
3. **No mobile unit test suite on `origin/dev`:** `mobile/package.json` has no `test` script; only TypeScript type-checking (`tsc --noEmit`) is available.
4. **Slow `ApiServerTest` execution:** `ApiServerTest` took `86.48 s` out of `01:37 min` total Maven runtime.
5. **PostgREST `ilike` search filter escaping on `origin/dev`:** `supabase/functions/medfinder-api/db.ts` on `origin/dev` uses `ilike` with `escapePostgrestLike` for medicine search queries without escaping/quoting regex/filter delimiters such as commas or parentheses. *(Note: open team PR #5 proposes a fix for `searchMedicinesByName`.)*
6. **Blank `status` filter handling in Java `ReservationController` on `origin/dev`:** Query parameter `?status=` with blank value is ignored rather than rejected, and uppercasing is locale-dependent. *(Note: open team PR #4 proposes a fix.)*
7. **Outdated `"Java backend"` wording in mobile UI/comments on `origin/dev`:** `PharmacyReservationDetailsScreen.tsx` and `apiConfig.ts` still reference the Java backend where the hosted Edge Function is now used. *(Note: open team PR #6 proposes a fix.)*
8. **Pharmacy profile editing not implemented:** `PharmacyProfileScreen` shows only account-level fields (`userId`, `username`, `email`, `role`); pharmacy name, address, phone, and opening hours cannot be viewed or edited after registration.
9. **No coordinates captured for newly registered pharmacies:** `PharmacyRegisterScreen` and `rpc_register_pharmacy` do not accept `latitude` / `longitude`. Newly registered pharmacies have `NULL` coordinates, so they are excluded from GPS nearby search and do not show **Get Directions**.
10. **Prototype / estimated data disclaimer:** The 170 seeded prototype pharmacies use real geocoded locations, while their prices and stock quantities are simulated estimates (`is_prototype = TRUE`, `is_estimated = TRUE`). Not all pharmacies or stock counts are real-time verified.
11. **Stateless Edge Function rate limiting:** Hosted Deno isolates do not implement cross-isolate `429` rate limiting on auth endpoints (unlike Java's single-JVM `RateLimiter`).
12. **Minor UX polish:** Reservation lists/details show numeric IDs (`Pharmacy #ID`, `Customer #ID`, `Medicine #ID`), and `mobile/app.json` sets `"name": "mobile"`.

---

## 6. Recommendations Before Final Release

1. **Merge and verify open team PRs targeting `dev`:** Review and merge the pending PRs for Java status filter validation (#4), Supabase search regex escaping (#5), mobile wording cleanup (#6), and README documentation (#7), then re-run `deno test`, `tsc --noEmit`, and Maven tests.
2. **Deploy updated Edge Function (if PR #5 is merged):** Redeploy `medfinder-api` only after owner approval and verify `GET /api/medicines/search` against non-mutating queries.
3. **Run full `42/42` Maven suite against an isolated local PostgreSQL 17 test DB:** Ensure the Java backend tests run against a disposable local DB rather than `.env`/Supabase.
4. **Resolve JDK 25 alignment:** Either install/test on JDK 25 or align `pom.xml` with the team's standard JDK version so default `.\mvnw.cmd test` works out of the box.
5. **Perform one final presentation rehearsal on a physical Android device (with approved temporary test accounts, cleaned up afterward):** Specifically cover the **on-device Customer & Pharmacy registration forms** and `CreateMedicineScreen` UI, plus search, GPS nearby, Google Maps directions, inventory CRUD, and reservation approve/reject/cancel using the hosted `preview` APK (`eas build --platform android --profile preview`).
6. **Keep known limitations visible in the presentation:** Clearly state which pharmacies/inventory are prototype estimates, that newly registered pharmacies lack coordinates for GPS nearby/directions, and that pharmacy profile editing is planned future work.


---

## 7. 2026-12-27 Update — Physical Device Verification (Category-Nearby Search, App Label, and Offline Behavior)

- **Date:** 2026-12-27
- **Target Branch:** `dev` (`origin/dev` base: `e049452a876478d80a92ae4ccc6970f43940700e`)
- **Prepared for Review by:** `Sisay-1234` (Quality Assurance and Testing — *not committed; pending Sisay's own review and commit*)
- **Physical Test Device:** Samsung Galaxy M13 (`SM-M135FU`), Android `14` (API `34`), OneUI `6.1`
- **Package & Version:** `com.medfinder.mobile`, `versionName=1.0.0`, `versionCode=1`
- **Builds Verified:**
  - Prior preview APK (launcher label fix, PR `#9`): `d9a6458c-3a91-4f97-9917-3a5f018712da` (`application-label:'MedFinder'`)
  - Updated preview APK (category-nearby search fix, PR `#11`): `bbf06851-d0b5-4bcf-9063-76c1bddcc8b7` (`77,624,109` bytes, `application-label:'MedFinder'`, installed via `adb install -r` with `firstInstallTime=2026-12-21 20:17:52` preserved)
- **Production Safety:** Read-only customer queries only. No production accounts, inventory records, or reservations were created or modified, and no Edge Function deployment occurred.

### 7.1 Physical-Device Test Results — Category-Nearby & Search Workflows (APK `bbf06851`)

| # | Test Scenario | Status | Observed Physical-Device Evidence |
|---:|---|---|---|
| 1 | **Painkiller category nearby search (`10 km`)** | **PASS** | Previous validation error (`"Please enter a medicine name before searching nearby pharmacies."`) no longer appears. Banner showed **`Nearby within 10 km • Painkiller`** with **`All in Category`** link. Displayed **`Acetylsalicylic Acid (Low-Dose Aspirin) 81 mg`** at **`Kenema Pharmacy (Akaki Kality (near Kality Bus Station))`**, `130.00 ETB`, `Estimated stock (45)`, **`5.8 km away`**. |
| 2 | **`5 km` radius empty state** | **PASS** | Switching radius `10 km` → **`5 km`** displayed banner **`Nearby within 5 km • Painkiller`** (`5 km` chip active) and empty-state card: `"No in-stock Painkiller pharmacies found within 5 km. Try a wider radius or view all in category."` (consistent with the closest result being `5.8 km away`). |
| 3 | **`25 km` radius results** | **PASS** | Switching radius `5 km` → **`25 km`** refetched GPS (`"Getting your location..."`) and displayed **`Nearby within 25 km • Painkiller`** with `Kenema Pharmacy` (`5.8 km away`, `130.00 ETB`). |
| 4 | **Pull-to-refresh preserves category and radius** | **PASS** | Swipe-down refresh kept **`Nearby within 25 km • Painkiller`** and `Kenema Pharmacy` (`5.8 km away`) intact without resetting mode or radius. |
| 5 | **Compare Prices → Back to Results** | **PASS** | From category-nearby results, tapping **Compare Prices** opened `Price Comparison: Acetylsalicylic A...` (`Geshen Pharmacy`, `120.00 ETB`, `Estimated stock (40)`). Tapping **Back to Results** restored **`Nearby within 25 km • Painkiller`**, `Nearest first`, and **`5.8 km away`**. |
| 6 | **All in Category resets nearby-search state** | **PASS** | Tapping **All in Category** returned cleanly to **`Category: Painkiller`** (`Lowest price first`, `Zogdom Pharmacy`, `100.00 ETB`) with no stale nearby banner or distance badges. |
| 7 | **Antihistamine category nearby search & layout** | **PASS** | Category screen loaded `Cetirizine 10 mg` (`Alemtena Pharmacy`, `120.00 ETB`). Nearby mode rendered **`Nearby within 10 km • Antihistamine`** alongside **`All in Category`** on one line with no truncation or overlap, returning **`Loratadine 10 mg`** at **`Gerji Pharmacy`** (`175.00 ETB`, `Estimated stock (53)`, **`9.1 km away`**). |
| 8 | **Existing `Amoxicillin` name-based nearby search** | **PASS** | Returned **`Nearby within 10 km`** with **`General Search`** (no stale category state) and **`Amoxicillin + Clavulanic Acid 500 mg + 125 mg`** at **`Kenuma Drug Store`** (`535.00 ETB`, `Estimated stock (44)`, **`6.4 km away`**). |
| 9 | **In-stock filtering (category mode)** | **PARTIAL** | The **In-stock only** switch toggled ON and OFF cleanly in `Category: Painkiller` without errors. Because the top visible `Painkiller` listings were already in stock (`Estimated stock (51)`, `(35)`), visual removal of an out-of-stock record was not observed on the device. Out-of-stock exclusion logic (`available === true && availableQuantity > 0`) is covered by automated unit test `filterCategoryResults`. |

### 7.2 Additional Physical-Device Checks (2026-12-27)

| Check | Status | Observed Physical-Device Evidence |
|---|---|---|
| **Android launcher label (`MedFinder`)** | **PASS** | Verified via `aapt dump badging` on both built and pulled installed `base.apk` (`application-label:'MedFinder'`, `application-label-en-GB:'MedFinder'`) and visually in Android **Settings → App info** (previously displayed `mobile`). |
| **Google Maps directions (prior preview build `956bc5d1`)** | **PASS** | Tapping **Get Directions** launched `com.google.android.apps.maps/.MapsActivity` with driving route (`18 min`, `9.2 km`). |
| **My Reservations screen (read-only)** | **PASS** | Rendered empty state (`"No Reservations Yet"`) cleanly with status filter chips (`All`, `Pending`, `Approved`, `Rejected`, `Cancelled`). |
| **Offline behavior (Airplane Mode)** | **PASS (graceful failure, no offline search)** | Enabled Airplane Mode (`airplane_mode_on: 1`, `Active default network: none`). After `force-stop` and relaunch offline, the app did not crash and restored the active session from `expo-secure-store`. Previously rendered results stayed visible only while kept in memory; fresh category search offline displayed `"Unable to reach the MedFinder server. Please check that the backend is running."` plus a `"Search Unavailable"` card with **Retry**. After disabling Airplane Mode, Wi-Fi reconnected in 6s and retrying loaded fresh results without restarting. |
| **Session persistence on `adb install -r` of `bbf06851`** | **FAIL / NOT ACTIVE** | First launch after installing `bbf06851` opened to the **Welcome** screen (`Sign In / Register` / `Browse as Customer`). Because `firstInstallTime` was unchanged (`2026-12-21 20:17:52`), no uninstall occurred; most likely the stored bearer token expired naturally or the account was signed out between runs. Manual sign-in was completed before testing Section 7.1. |

### 7.3 Automated Non-Production Tests (PR `#11` Fix Branch)

These checks run strictly offline with no production database access and are separate from the physical-device results above:

| Command | Result | Scope |
|---|---|---|
| `npx tsc --noEmit` *(in `mobile/`)* | **PASS** (exit `0`) | TypeScript compilation across app source (`**/*.test.ts` excluded via `mobile/tsconfig.json`). |
| `node --test src/utils/nearbySearch.test.ts` *(in `mobile/`)* | **PASS** (`8 passed \| 0 failed`) | Covers Haversine calculation, Java `InventoryRepository` 3-decimal parity (`4.331` / `1.344` km), invalid/missing coordinate handling, radius filtering, same-pharmacy two-medicine sorting, invalid user coordinates, `filterCategoryResults` (`inStockOnly`), and name-vs-category precedence (`resolveNearbySearchTarget`). |
| `deno test --allow-env supabase/functions/medfinder-api/index.test.ts` | **PASS** (`6 passed \| 0 failed`) | Full 23-route Edge Function router, PBKDF2/HMAC parity, PostgREST wire/escaping, body-size limits, and security checks. |

### 7.4 Confirmed Defect Reproduction & Remaining UX Limitations

1. **Category-based nearby search validation bug *(fixed in open PR `#11`, pending merge into `dev`)*:**
   - *Reproduction (on `origin/dev` `e049452` / APK `d9a6458c`):* Log in as Customer → **Browse Categories** → **Painkiller** → tap **Find Nearby Pharmacies** → error banner displayed `"Please enter a medicine name before searching nearby pharmacies."`
   - *Root cause:* `MedicineSearchScreen` left `query` empty in `category` mode, and `handleNearbySearch` validated only `query.trim()` while ignoring `activeCategory` (even though `/api/medicines/category` already returns `latitude` and `longitude`).
   - *Status:* Fix verified on Galaxy M13 via APK `bbf06851`; open as PR `#11` targeting `dev`.
2. **Offline error banner wording:** On network loss, the red banner reports `"Please check that the backend is running."`, which can confuse end users who simply lack internet connectivity (the `"Search Unavailable"` card underneath is clearer).
3. **Fresh GPS request on radius change:** Tapping `5 km` / `10 km` / `25 km` requests a new GPS fix each time, causing ~8–10+ second waits indoors (`"Getting your location..."`).
4. **My Reservations chip clipping:** On a 1080px-wide screen, the `Cancelled` status chip extends slightly off the right edge (horizontally scrollable, not obvious at a glance).
5. **`In-stock only` switch in `nearby` mode:** Remains interactive during `nearby` mode even though nearby results are always filtered to in-stock listings.

### 7.5 Workflows Blocked / Not Tested in This 2026-12-27 Pass

The following workflows were **not** executed live on the Galaxy M13 in this pass and must **not** be reported as passed from this run:
- **Customer login / logout round-trip** (manual sign-in was performed by the device owner; logout was not re-tested).
- **Customer reservation creation and cancellation** (requires approved non-production test data / accounts).
- **All Pharmacy account workflows** (login/logout, dashboard, profile, inventory add/edit/remove, incoming reservations, approve/reject, and live stock deduction) — blocked because no designated non-production Pharmacy test account credentials were available, and prototype pharmacy accounts are intentionally blocked from login.
- **Note on prior historical evidence:** End-to-end reservation and pharmacy workflows were previously recorded in `docs/supabase-migration/stage-m2/M2_STEP_7B_COMPLETE_PHYSICAL_WORKFLOW_REPORT.md` (2026-12-24) using temporary accounts that were subsequently deleted during cleanup.
