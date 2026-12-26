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
