# MedFinder

### A Smart Medicine Availability and Pharmacy Finder System

MedFinder is a full-stack medicine availability, price comparison, and reservation system consisting of a **React Native (Expo)** mobile application, a **Supabase Edge Function (`medfinder-api`)** used by hosted preview/production mobile builds, a **Core Java 25 REST API** preserved for local development and OOP coursework, and a **Supabase PostgreSQL 17** database.

---

## Problem Statement

Finding specific medicines can be difficult when people do not know which pharmacies have them in stock. This often results in unnecessary travel, wasted time, and difficulty comparing medicine prices. MedFinder lets customers search available medicines, compare prices, check nearby geocoded pharmacies, and submit reservation requests while giving pharmacies tools to manage inventory and reservation approvals.

---

## Architecture

MedFinder separates the mobile client from database credentials and authorization logic using two backend runtimes backed by the same PostgreSQL 17 schema:

- **Hosted Mobile API (Preview / Production):** React Native (Expo) → Supabase Edge Function (`supabase/functions/medfinder-api`, Deno/TypeScript, `verify_jwt = false` with custom HMAC-SHA256 bearer-token verification) → PostgREST + `service_role`-only PostgreSQL RPC functions (`rpc_*`).
- **Local Development / Coursework Backend:** React Native (Expo) → Core Java 25 REST API (`com.medfinder.api.ApiServer`, JDK `HttpServer` on `127.0.0.1:8080`) → JDBC (`PreparedStatement` + transactions) → PostgreSQL 17 over SSL.

Both backends share the same 23-route REST contract, `PBKDF2WithHmacSHA256` password hashing, and HMAC-SHA256 token format. Row-Level Security (RLS) is enabled on all seven tables; atomic writes and nearby-distance queries run server-side.

---

## Main Features

- Medicine search by name and category
- In-stock availability filtering
- Location-aware **Find Nearby Pharmacies** search (on-demand GPS via `expo-location`, Haversine distance in km, `5 km` / `10 km` / `25 km` radius chips, **Nearest first** vs. **Lowest price first** sorting, and external **Get Directions** via Google Maps)
- Pharmacy location, contact information, and clear **Estimated price** / **Estimated stock** indicators for prototype data *(not all pharmacies or inventory counts are real-time verified — see Known Limitations)*
- Cross-pharmacy price comparison (sorted lowest to highest)
- Pharmacy medicine catalog & inventory management (add, price update, exact stock update, remove)
- Atomic medicine reservation requests (create, approve, reject, cancel)
- Role-separated Customer and Pharmacy accounts with bearer-token authentication

---

## Technologies

- **Hosted API (Edge Function):** Supabase Edge Functions (`supabase/functions/medfinder-api/`, Deno / TypeScript), PostgREST, PostgreSQL RPC functions (`service_role` only)
- **Java Backend (Local Dev / Coursework):** Java 25, built-in JDK `com.sun.net.httpserver.HttpServer`, Gson 2.11.0, Maven Wrapper (`mvnw` / `mvnw.cmd`)
- **Database:** Supabase PostgreSQL 17 over SSL via PostgreSQL JDBC (`42.7.4`), with Row-Level Security (RLS)
- **Mobile Frontend:** React Native (`0.88.2`), Expo (`~58.1.4`), TypeScript (`~6.0.3`), React Navigation, `expo-secure-store`, `expo-location` (`~58.0.24`), EAS Build (`mobile/eas.json`)
- **Testing:** Deno test (`supabase/functions/medfinder-api/index.test.ts`), JUnit 5 (`5.11.4`), Core Java OOP integration suite (`com.medfinder.test.Main`), TypeScript (`tsc --noEmit`), Expo Android export

---

## Prerequisites

- **Java JDK 25** (configured in `pom.xml`); note that local verification in this workspace ran on **JDK 22** using `-Dmaven.compiler.release=22`
- **Maven Wrapper** (included in the repository: `mvnw.cmd` on Windows, `./mvnw` on macOS/Linux — no global Maven installation required)
- **Node.js `>= 22.6` (Node 24 LTS recommended) and npm** (for the Expo mobile project under `mobile/` and built-in `node --test` TypeScript stripping)
- **Deno** (optional, for running the mocked `supabase/functions/medfinder-api/index.test.ts` suite offline)
- **Supabase PostgreSQL** project (Session Pooler host, port, database name, user, and password)
- **Physical Android phone** with **USB Debugging** enabled and **Expo Go** (compatible with Expo SDK 58) installed from Google Play Store
- **Android SDK `platform-tools` (`adb`)** on the host machine for USB reverse port forwarding

---

## Project Structure

```text
MedFinder/
├── pom.xml                               # Maven configuration (Java 25, JDBC, Gson, JUnit 5)
├── mvnw / mvnw.cmd                       # Maven Wrapper scripts
├── CONTRIBUTING.md                       # Branch strategy, assignments, and PR workflow
├── .env.example                          # Environment variable template (no real secrets)
├── supabase/
│   ├── config.toml                       # Edge Function config (verify_jwt = false)
│   └── functions/medfinder-api/          # Hosted Deno/TypeScript API (index, router, auth, db, errors, tests)
├── src/
│   ├── com/medfinder/
│   │   ├── api/                          # ApiServer (JDK HttpServer), HttpHelper, ApiExecutorFactory
│   │   ├── config/                       # DatabaseConnection (loads .env / env vars)
│   │   ├── controller/                   # AuthController, SearchController, InventoryController, ReservationController
│   │   ├── dto/                          # JSON request and response DTOs
│   │   ├── exception/                    # ApiException
│   │   ├── model/                        # User, Customer, Pharmacy, Medicine, Inventory, Reservation models
│   │   ├── repository/                   # JDBC repositories with PreparedStatement & transactions
│   │   ├── security/                     # TokenService (HMAC-SHA256), AuthContext, RateLimiter
│   │   ├── service/                      # AuthService, SearchService, InventoryService, ReservationService
│   │   ├── tool/                         # PrototypeSeedImporter (prototype CSV loader)
│   │   ├── util/                         # PasswordUtil (PBKDF2WithHmacSHA256)
│   │   └── test/                         # Main (OOP test suite) and DatabaseIntegrationTest
│   └── test/java/com/medfinder/test/     # JUnit 5 automated backend & API tests
├── mobile/                               # Expo React Native TypeScript mobile application
│   ├── package.json
│   ├── app.json
│   ├── eas.json                          # EAS Build profiles (development, preview APK, production)
│   └── src/
│       ├── auth/                         # AuthContext and expo-secure-store token persistence
│       ├── components/                   # Reusable UI components
│       ├── navigation/                   # RootNavigator (role-separated Auth, Customer, Pharmacy stacks)
│       ├── screens/                      # Welcome, Auth, Customer, and Pharmacy screens
│       ├── services/                     # Typed API client and endpoint service modules
│       ├── theme/                        # Color palette
│       ├── types/                        # API DTO and navigation parameter types
│       └── utils/                        # Input validation helpers
└── docs/
    ├── api-documentation/                # REST API reference and contract checklist
    ├── database-design/                  # schema.sql, migrations/001_add_prototype_seed_support.sql, design notes
    ├── data-research/                    # Prototype seed CSVs (170 pharmacies, 40 medicines, 1,700 inventory rows)
    ├── presentation/                     # Final presentation and individual defense guides
    ├── security/                         # Security audit report and remediation plan
    └── supabase-migration/               # Stage M1/M2 migration audits, SQL drafts, and validation reports
```

---

## Database Configuration

MedFinder connects to Supabase PostgreSQL via SSL using environment variables or a local `.env` file in the repository root (excluded from Git by `.gitignore`).

1. Copy `.env.example` to `.env` in the repository root:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Open `.env` and fill in your Supabase **Session Pooler** connection details (never commit `.env` or share credentials):
   - `DB_HOST` — Supabase Session Pooler hostname
   - `DB_PORT` — `5432`
   - `DB_NAME` — `postgres`
   - `DB_USER` — `postgres.<your_project_ref>`
   - `DB_PASSWORD` — Your database password
   - `DB_SSLMODE` — `require`
   - `DB_CONNECT_TIMEOUT_SECONDS` — `15` (default)
   - `DB_SOCKET_TIMEOUT_SECONDS` — `30` (default)
3. Apply [docs/database-design/schema.sql](docs/database-design/schema.sql) to your Supabase database if the seven tables (`users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, `reservation_items`) have not been created yet, and apply [001_add_prototype_seed_support.sql](docs/database-design/migrations/001_add_prototype_seed_support.sql) for coordinate and prototype-flag columns.
4. *(Optional prototype dataset)* `com.medfinder.tool.PrototypeSeedImporter` imports **170** geocoded Addis Ababa pharmacies, **40** medicines, and **1,700** inventory rows (see [IMPORT_INSTRUCTIONS.md](docs/data-research/prototype-seed/IMPORT_INSTRUCTIONS.md)). **Important:** pharmacy coordinates are real geocoded locations, whereas prototype prices and stock quantities are simulated estimates (`is_estimated = TRUE`, `is_prototype = TRUE`), and synthetic prototype accounts are blocked from login.
5. Verify database connectivity:
   ```powershell
   .\mvnw.cmd -q compile
   $pgJar = "$env:USERPROFILE\.m2\repository\org\postgresql\postgresql\42.7.4\postgresql-42.7.4.jar"
   $gsonJar = "$env:USERPROFILE\.m2\repository\com\google\code\gson\gson\2.11.0\gson-2.11.0.jar"
   java -cp "target\classes;$pgJar;$gsonJar" com.medfinder.config.DatabaseConnection
   ```

---

## Backend Configuration and Startup

The REST API requires `API_TOKEN_SECRET` (a random secret of at least 32 characters) in `.env` or your environment variables.

### Required & Default API Variables
- `API_TOKEN_SECRET` — **Required** signing key for HMAC-SHA256 bearer tokens (minimum 32 bytes)
- `API_HOST` — Bind address (default: `127.0.0.1`)
- `API_PORT` — Bind port (default: `8080`)
- `API_TOKEN_TTL_SECONDS` — Token lifetime in seconds (default: `3600`)

### Start `ApiServer` (Windows PowerShell)
From the repository root:

```powershell
# Ensure API_TOKEN_SECRET is set in .env or in the current PowerShell session:
# $env:API_TOKEN_SECRET = "<your-32+-char-random-secret>"

.\mvnw.cmd -q compile
$pgJar = "$env:USERPROFILE\.m2\repository\org\postgresql\postgresql\42.7.4\postgresql-42.7.4.jar"
$gsonJar = "$env:USERPROFILE\.m2\repository\com\google\code\gson\gson\2.11.0\gson-2.11.0.jar"
java -cp "target\classes;$pgJar;$gsonJar" com.medfinder.api.ApiServer
```

The server binds to `http://127.0.0.1:8080` by default.

### Verify Health
In another terminal:

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/health"
```

Expected response includes `"status": "UP"`.

### Hosted Supabase Edge Function (`medfinder-api`)
Hosted mobile `preview` and `production` builds target the deployed Edge Function URL configured in `mobile/eas.json` and `mobile/src/services/apiConfig.ts`:

```text
https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api
```

In `supabase/functions/medfinder-api/index.ts`, the Edge Function reads these server-side environment variables (never expose values in client code or Git):
- `SUPABASE_URL` *(required)*
- `SUPABASE_SERVICE_ROLE_KEY` *(required)*
- `API_TOKEN_SECRET` *(required, minimum 32 bytes)*
- `API_TOKEN_TTL_SECONDS` *(optional, default `3600`)*
- `API_ALLOWED_ORIGINS` *(optional, default `*`)*

---

## Mobile Application Setup

1. Navigate to the `mobile` directory:
   ```powershell
   Set-Location .\mobile
   ```
2. Install npm dependencies:
   ```powershell
   npm install
   ```
3. Set the API base URL for physical-device USB testing:
   ```powershell
   $env:EXPO_PUBLIC_API_URL = "http://127.0.0.1:8080"
   ```
4. Start the Expo Metro bundler:
   ```powershell
   npx expo start --localhost --port 8081
   ```
5. Open **Expo Go** on your connected Android phone (or launch `exp://127.0.0.1:8081` via `adb` once USB reverse forwarding is active).

---

## Physical Android Device Connection (USB Reverse Forwarding)

1. Connect your Android phone via USB with **USB Debugging** enabled and confirm it is authorized:
   ```powershell
   adb devices
   ```
   Confirm your device appears with status `device`.
2. Forward both the backend (`8080`) and Metro bundler (`8081`) ports over USB:
   ```powershell
   adb reverse tcp:8080 tcp:8080
   adb reverse tcp:8081 tcp:8081
   adb reverse --list
   ```
3. Why `http://127.0.0.1:8080` works on the phone: `adb reverse` tunnels TCP connections from `127.0.0.1:8080` and `127.0.0.1:8081` on the phone directly to `127.0.0.1:8080` (Java `ApiServer`) and `127.0.0.1:8081` (Expo Metro) on your PC over USB. You do not need to expose `ApiServer` on `0.0.0.0` or open Windows Firewall ports.

---

## Building the Hosted Android Preview APK (EAS Build)

`mobile/eas.json` defines an internal Android APK `preview` profile (`distribution: "internal"`, `android.buildType: "apk"`) configured with `EXPO_PUBLIC_API_URL` pointing to the deployed Supabase Edge Function (`https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api`). The Android package ID in `mobile/app.json` is `com.medfinder.mobile`.

From `mobile/` (requires an Expo account authenticated with EAS CLI `>= 16.0.0`):

```powershell
eas build --platform android --profile preview
```

Install the resulting APK on an Android device for testing or presentation. No local Java backend or USB reverse forwarding is needed when using the hosted `preview` APK.

---

## Main Application Workflows

### Customer Workflow
1. Choose **Customer** from the Welcome / Account Type screen, then register or log in.
2. Search medicines by name, browse by category (`Painkiller`, `Antibiotic`, `Vitamin`, `Antihistamine`, `Other`), or filter by **In-stock only**.
3. Tap **Find Nearby Pharmacies** to grant foreground GPS permission on demand, switch between `5 km`, `10 km`, and `25 km` radius chips, toggle **Nearest first** or **Lowest price first**, and tap **Get Directions** to open Google Maps for pharmacies with coordinates.
4. Tap **Compare Prices** to view exact-name matches sorted from lowest to highest price (prototype listings display clear **Estimated price** / **Estimated stock** labels).
5. Tap **Reserve**, choose a quantity, review the summary, and submit (`PENDING` reservation).
6. View reservation history in **My Reservations** (filter by status or cancel `PENDING` reservations).
7. Sign out from the dashboard or profile screen.

### Pharmacy Workflow
1. Choose **Pharmacy**, then register (account + pharmacy details) or log in.
2. Open **Inventory Overview** -> **+ Add Medicine to Inventory** to search the shared catalog or create a new medicine entry, then set selling price and initial stock.
3. Update selling price, update exact stock quantity, or remove items from pharmacy inventory.
4. Open **Incoming Reservations** or **All Reservations**, inspect **Reservation Details**, and **Approve** (atomically deducting stock) or **Reject** pending requests.
5. Sign out from the dashboard or profile screen.

---

## API Documentation

- Full endpoint, DTO, authentication, rate-limiting, and error documentation: [docs/api-documentation/README.md](docs/api-documentation/README.md)
- API contract verification checklist: [docs/api-documentation/API_CONTRACT_CHECKLIST.md](docs/api-documentation/API_CONTRACT_CHECKLIST.md)
- Database schema: [docs/database-design/schema.sql](docs/database-design/schema.sql)

---

## Testing

### Supabase Edge Function Deno Tests
From the repository root (requires Deno installed; no production database access required):

```powershell
deno test supabase/functions/medfinder-api/index.test.ts
```

### Backend JUnit 5 Suite
The database-backed JUnit tests require a disposable PostgreSQL database on the local machine. They run in an isolated database mode and do not use the application's `DB_*` environment variables or `.env` file. Hosted databases, including Supabase, are rejected. If no `MEDFINDER_TEST_DB_*` variables are set, database-backed JUnit tests skip cleanly so ordinary unit tests still run offline; if any `MEDFINDER_TEST_DB_*` variable is configured, verification fails closed.

1. Install PostgreSQL locally. Before running any setup command that changes a database, compare the local cluster's system identifier with the server reached over loopback. Replace the data-directory path with the one for the local PostgreSQL instance:
   ```powershell
   $pgDataDirectory = "C:\Program Files\PostgreSQL\17\data"
   $controlOutput = & pg_controldata -D $pgDataDirectory
   if ($LASTEXITCODE -ne 0) { throw "Could not read the local PostgreSQL cluster identity." }
   $identifierMatch = $controlOutput | Select-String -Pattern 'Database system identifier:\s*(\d+)'
   if (-not $identifierMatch) { throw "Could not find the local PostgreSQL system identifier." }
   $localSystemIdentifier = $identifierMatch.Matches[0].Groups[1].Value
   $serverSystemIdentifierOutput = & psql --no-psqlrc --quiet --tuples-only --no-align `
     --host=127.0.0.1 --port=5432 --username=postgres --dbname=postgres `
     --command="SELECT system_identifier::text FROM pg_control_system();"
   if ($LASTEXITCODE -ne 0) { throw "Could not verify the loopback PostgreSQL cluster identity." }
   $serverSystemIdentifier = ($serverSystemIdentifierOutput -join "").Trim()
   if ($serverSystemIdentifier -ne $localSystemIdentifier) {
     throw "The loopback PostgreSQL server is not the local cluster. No test database setup was performed."
   }
   ```
   This comparison uses the local data directory, not the server address, so a loopback tunnel to another cluster fails before the setup commands below.
2. Create a dedicated test role and database only after the identity comparison succeeds. These commands target loopback:
   ```powershell
   createuser --host=127.0.0.1 --port=5432 --username=postgres --pwprompt medfinder_test
   createdb --host=127.0.0.1 --port=5432 --username=postgres --owner=medfinder_test medfinder_test
   ```
3. Apply the application schema to this disposable database:
   ```powershell
   psql --host=127.0.0.1 --port=5432 --username=medfinder_test --dbname=medfinder_test --file=docs/database-design/schema.sql
   ```
4. Create a local guard token and install the database identity marker as the local PostgreSQL administrator. The script requires the expected system identifier and exits before creating or changing the marker if it does not match:
   ```powershell
   $env:MEDFINDER_TEST_DB_GUARD_TOKEN = [guid]::NewGuid().ToString("N")
   psql --host=127.0.0.1 --port=5432 --username=postgres --dbname=medfinder_test `
     --set=expected_system_identifier="$localSystemIdentifier" `
     --set=guard_token="$env:MEDFINDER_TEST_DB_GUARD_TOKEN" `
     --file=src/test/resources/test-database-guard.sql
   ```
5. Configure the test-only connection in the current PowerShell session. Enter the local role's password; do not put these settings in `.env` or commit them:
   ```powershell
   $env:MEDFINDER_TEST_DB_HOST = "127.0.0.1"
   $env:MEDFINDER_TEST_DB_PORT = "5432"
   $env:MEDFINDER_TEST_DB_NAME = "medfinder_test"
   $env:MEDFINDER_TEST_DB_USER = "medfinder_test"
   $env:MEDFINDER_TEST_DB_PASSWORD = "<local test-role password>"
   $env:MEDFINDER_TEST_DB_SYSTEM_IDENTIFIER = $localSystemIdentifier
   ```
6. Run the tests from the repository root:

```powershell
.\mvnw.cmd test
```

Maven Surefire forces isolated test mode for the entire test JVM. Every connection verifies the database name, login role, guard token, PostgreSQL server-side loopback address, and cluster system identifier against the value read from the local data directory before returning a connection to application code. The guard setup script also checks the expected cluster identifier before changing the marker. Do not configure these variables with hosted or production credentials or route the local port through a tunnel. The separately runnable `com.medfinder.test.DatabaseIntegrationTest` uses the same guard.

> **Note:** `pom.xml` sets `<maven.compiler.release>25</maven.compiler.release>`. In the documented M2 Step 10 test run, `42/42` tests passed on **JDK 22** using a Java 22 compiler-release override against a disposable local PostgreSQL 17 cluster. Running directly with Java 25 has not been verified locally.

### Core Java OOP Integration Suite
From the repository root:

```powershell
.\mvnw.cmd -q compile
$pgJar = "$env:USERPROFILE\.m2\repository\org\postgresql\postgresql\42.7.4\postgresql-42.7.4.jar"
$gsonJar = "$env:USERPROFILE\.m2\repository\com\google\code\gson\gson\2.11.0\gson-2.11.0.jar"
java -cp "target\classes;$pgJar;$gsonJar" com.medfinder.test.Main
```

### Mobile TypeScript & Android Export Checks
From `mobile/`:

```powershell
npx tsc --noEmit
npx expo export --platform android --output-dir .expo-export-tmp
Remove-Item -Recurse -Force .expo-export-tmp
```

---

## Known Limitations and Verification Status

- **Prototype & simulated data (not real-time verified):** The 170 seeded prototype pharmacies use real geocoded Addis Ababa coordinates, but their prices and stock quantities are simulated estimates flagged with `is_prototype = TRUE` and `is_estimated = TRUE`. Prototype accounts are blocked from login. Do not treat prototype inventory counts or prices as live pharmacy offers.
- **Pharmacy profile editing (not implemented):** `PharmacyProfileScreen` displays only account-level fields (`userId`, `username`, `email`, `role`) returned at login. There is no API endpoint to view or edit pharmacy name, address, phone number, or opening hours after registration.
- **Coordinates for newly registered pharmacies (not implemented):** `PharmacyRegisterScreen` and `rpc_register_pharmacy` do not capture `latitude` or `longitude`. Newly registered pharmacies have `NULL` coordinates, so they are excluded from GPS nearby radius search (`rpc_search_nearby_medicines`) and do not display the **Get Directions** button.
- **Registration UI verification status:** Customer and pharmacy registration endpoints (`POST /api/auth/register/customer`, `POST /api/auth/register/pharmacy`) were verified against the hosted Edge Function, and login, search, category, nearby GPS, directions, inventory, and reservation flows were exercised on a physical Android device (see `docs/supabase-migration/stage-m2/`). Separate on-device UI tap-through of the registration forms was not logged in the M2 device reports.
- **No distributed rate limiting on Edge Function:** Unlike Java's single-JVM `RateLimiter`, stateless Deno isolates do not enforce cross-isolate `429` rate limiting on auth routes.
- **Reservation screen labels (resolved in PR `#26`):** PR `#26` added single-query PostgREST joins in `supabase/functions/medfinder-api/db.ts` and formatting helpers in `mobile/src/utils/formatting.ts` to show resolved pharmacy, customer, and medicine names, with safe numeric ID fallbacks (`Pharmacy #ID`, `Customer #ID`, `Medicine #ID`) when older Edge Function responses omit names.
- **Java 25 local verification:** `pom.xml` targets Java 25, while historical `42/42` Maven test evidence ran on JDK 22 against a disposable local PostgreSQL 17 instance.
- **Mobile display name & package ID:** Production/preview builds use `com.medfinder.mobile`; local isolated Android demo mode (`docs/demo/LOCAL_ANDROID_DEMO.md`) uses a separate demo package ID and launcher name (`MedFinder Demo`). Check `mobile/app.config.js` for the dynamic configuration.

---

## Troubleshooting

- **Database connection failure**: Verify `.env` exists in the project root, `DB_SSLMODE=require` is set, and `DB_HOST`, `DB_PORT`, `DB_USER`, and `DB_PASSWORD` match your Supabase Session Pooler settings. Test with `com.medfinder.config.DatabaseConnection`.
- **Missing `API_TOKEN_SECRET`**: `ApiServer` refuses to start if `API_TOKEN_SECRET` is unset or shorter than 32 bytes. Set it in `.env` or `$env:API_TOKEN_SECRET` before starting `ApiServer`.
- **Backend not running**: If the mobile app shows `"Unable to reach the MedFinder server. Please check that the backend is running."`, confirm `ApiServer` is running and `http://127.0.0.1:8080/api/health` returns `UP`.
- **Phone cannot connect to backend or Expo Go**: Ensure `EXPO_PUBLIC_API_URL=http://127.0.0.1:8080` was set before starting Expo, and re-run `adb reverse tcp:8080 tcp:8080` and `adb reverse tcp:8081 tcp:8081`. Note that if the `adb` daemon restarts or the USB cable reconnects, `adb reverse` rules are cleared and must be re-applied.
- **Expo Go version mismatch**: Ensure the mobile app uses Expo SDK 58 and the phone has a compatible Expo Go version from Google Play Store.

---

## Project Team

1. Ziyad Darse
2. Dawit Shuma
3. Asiya Ahmed
4. Siyane Tadesse
5. Sisay Merga
6. Duguma Mekonnen

## Project Status

- **Architecture & Dual-Backend Parity:** See [docs/architecture/DUAL_BACKEND_PARITY.md](docs/architecture/DUAL_BACKEND_PARITY.md) for the route-by-route parity between Java `ApiServer` and the hosted Supabase Edge Function (`medfinder-api`).
- **Prototype Seed Status:** See [docs/data-research/prototype-seed/SEED_STATUS.md](docs/data-research/prototype-seed/SEED_STATUS.md) for the deployed schema/coordinate status and prototype data disclosures.
- **Verified working (hosted Edge Function + physical Android device):** Customer/pharmacy login, medicine search, category filtering, in-stock filtering, price comparison, GPS nearby search and Google Maps directions (for geocoded prototype pharmacies), pharmacy inventory CRUD (add, update price, update stock, remove), and reservation lifecycle (create, cancel, approve with atomic stock deduction, reject).
- **Partially implemented / limited:** Pharmacy profile viewing/editing, coordinates on newly registered pharmacies, cross-isolate Edge Function rate limiting, and separate on-device registration form UI verification (see **Known Limitations and Verification Status** above).
- **Automated offline test baseline (post-PR #15 and team integration):** Maven JUnit 5 (JDK 22 override; isolated DB-backed tests skip cleanly when no disposable local PostgreSQL test DB is configured), Deno Edge Function tests (local mocks), mobile TypeScript (`npx tsc --noEmit`), scoped Vitest (`apiConfig.test.ts`), and `node --test` suites (Node `>= 22.6`). See `docs/testing/QA_REPORT.md` for exact run counts.

- **Presentation Feedback & Business Roadmap:** See [docs/presentation/PRESENTATION_FEEDBACK_AND_BUSINESS_ROADMAP.md](docs/presentation/PRESENTATION_FEEDBACK_AND_BUSINESS_ROADMAP.md) for the CS2010 presentation feedback and the phased commercialization/scalability roadmap.

## Course Information

- Institution: Shaggar Institute of Technology
- Course: CS2010 – Object Oriented Programming
- Project: MedFinder
