# MedFinder — Final Presentation & Live Demonstration Guide

**Course:** CS2010 – Object Oriented Programming (Shaggar Institute of Technology)  
**Project:** MedFinder — A Smart Medicine Availability and Pharmacy Finder System

---

## A. Project Introduction

- **What MedFinder is:** A full-stack medicine availability, price comparison, and reservation platform with a **React Native (Expo)** mobile app, a **hosted Supabase Edge Function (`medfinder-api`, Deno/TypeScript)** serving preview/production builds, a **Core Java 25** object-oriented REST API preserved for local development and CS2010 coursework, and a **Supabase PostgreSQL 17** database.
- **Problem addressed:** Patients often visit multiple pharmacies in person because they do not know which pharmacy has a required medicine in stock or at what price.
- **Intended users:**
  - **Customers (`CUSTOMER`):** Patients or buyers searching for medicines, comparing prices, and reserving stock before visiting a pharmacy.
  - **Pharmacies (`PHARMACY`):** Pharmacy owners/staff managing their medicine catalog, prices, stock quantities, and incoming customer reservation requests.
- **High-level workflow:** Pharmacies publish medicines, prices, and stock to the shared PostgreSQL database through the Java REST API. Customers search available stock, compare prices across pharmacies, and submit `PENDING` reservations. Pharmacies then approve (atomically deducting stock) or reject requests.

---

## B. Main Features

### Customer Features
- **Account Registration & Login:** Dedicated customer registration and sign-in (`CustomerRegisterScreen`, `CustomerLoginScreen`).
- **Customer Dashboard:** Quick search bar, category shortcuts (`Painkiller`, `Antibiotic`, `Vitamin`, `Antihistamine`, `Other`), reservation access, and account summary (`CustomerDashboardScreen`).
- **Medicine Search, Nearby Pharmacies & Directions:** Search by medicine name or category, tap **Find Nearby Pharmacies** (on-demand GPS via `expo-location`), filter by `5 km` / `10 km` / `25 km` radius, toggle **Nearest first** or **Lowest price first**, view **Estimated price** / **Estimated stock** labels on prototype listings, and open external Google Maps directions via **Get Directions** (`MedicineSearchScreen`, `MedicineResultCard`).
- **In-Stock Filtering & Price Comparison:** Filter out-of-stock entries (`In-stock only`) and compare exact-name matches sorted lowest-to-highest price (`Compare Prices`).
- **Medicine Reservation:** Choose quantity, preview `Estimated Total`, and submit a `PENDING` reservation (`ReservationFormScreen`).
- **Reservation History & Cancellation:** View reservations filtered by status (`All`, `Pending`, `Approved`, `Rejected`, `Cancelled`) and cancel `PENDING` reservations (`CustomerReservationsScreen`).
- **Profile & Logout:** View account details (`CustomerProfileScreen`) and sign out with confirmation.

### Pharmacy Features
- **Account Registration & Login:** Pharmacy owner account + pharmacy details registration and sign-in (`PharmacyRegisterScreen`, `PharmacyLoginScreen`).
- **Pharmacy Dashboard:** Live pending reservation count badge, quick links to reservations and inventory, and account summary (`PharmacyDashboardScreen`).
- **Reservation Management & Details:** Filter reservations by status, view itemized `Reservation Details` (`PharmacyReservationDetailsScreen`), and **Approve** or **Reject** `PENDING` requests.
- **Shared Medicine Catalog:** Search the shared catalog (`MedicineCatalogScreen`) or create a new medicine entry (`CreateMedicineScreen`).
- **Pharmacy Inventory Management:** Add a catalog medicine with selling price and initial stock (`AddInventoryScreen`), update selling price (`EditInventoryPriceScreen`), set exact stock quantity (`EditInventoryStockScreen`), or remove an item from pharmacy inventory without deleting the shared catalog entry (`PharmacyInventoryScreen`).
- **Profile & Logout:** View pharmacy account details (`PharmacyProfileScreen`) and sign out with confirmation.

---

## C. System Architecture

MedFinder uses a **dual-backend architecture** sharing the same PostgreSQL 17 schema and 23-route REST contract (see `docs/architecture/DUAL_BACKEND_PARITY.md`):

- **Hosted Preview / Production Mobile App:** React Native (Expo / TypeScript) → **Supabase Edge Function (`medfinder-api`, Deno/TypeScript)** → PostgREST + `service_role`-only atomic PostgreSQL RPC functions (`rpc_*`).
- **Local Development / OOP Coursework Backend:** React Native (Expo / TypeScript, demo mode) → **Core Java 25 REST API (`ApiServer` + Controllers + Services + JDBC Repositories)** → PostgreSQL 17 over SSL.

```mermaid
flowchart LR
    Mobile["React Native Mobile App (Expo / TypeScript)"] -->|"Hosted preview/prod (HTTPS + Bearer Token)"| Edge["Supabase Edge Function (medfinder-api, Deno)"]
    Mobile -.->|"Local dev / demo (HTTP + Bearer Token)"| ApiServer["Java ApiServer (JDK HttpServer :8080)"]
    Edge -->|"PostgREST + service_role RPCs"| DB[("Supabase PostgreSQL 17 (RLS Enabled)")]
    ApiServer -->|"JDBC + SSL + Transactions"| DB
```

### Why the Mobile App Does Not Connect Directly to the Database
1. **Credential Security:** Embedding Supabase host/user/password credentials in a mobile bundle would expose the database to anyone inspecting the app. Keeping JDBC credentials in the Java backend protects the database.
2. **Authorization & Role Enforcement:** The Java backend verifies HMAC-SHA256 bearer tokens (`TokenService`) and enforces `CUSTOMER` vs. `PHARMACY` permissions and resource ownership (`customerId` / `pharmacyId`) server-side.
3. **Atomic Business Logic & Concurrency:** Stock deduction during reservation approval uses PostgreSQL transactions and row-level locking (`SELECT ... FOR UPDATE`) inside `ReservationRepository`—logic that must run on a trusted server, not on a client device.
4. **Input Validation & Rate Limiting:** Request size limits, input bounds, and brute-force rate limiting (`RateLimiter`) are enforced centrally in `ApiServer` and `HttpHelper`.

---

## D. Java OOP Concepts in MedFinder

### 1. Encapsulation
Model fields are `private`, IDs are read-only (`getUserId()`, `getPharmacyId()`, `getMedicineId()`), setters validate inputs, and list getters return defensive copies:
```java
// From User.java
public void setEmail(String email) {
    if (email == null || email.trim().isEmpty() || !email.contains("@")) {
        throw new IllegalArgumentException("Email must be a valid non-empty address containing '@'.");
    }
    this.email = email.trim();
}

// From Customer.java & Pharmacy.java
public ArrayList<Reservation> getReservations() {
    return new ArrayList<>(reservations);
}
```

### 2. Inheritance
`Customer` extends `User`, inheriting `userId`, `username`, `email`, `password`, `role`, `login(...)`, `logout()`, and `updateProfile(...)`, and calling `super(...)` in both constructors:
```java
// From Customer.java
public class Customer extends User {
    private String phoneNumber;
    private String address;
    private ArrayList<Reservation> reservations;

    public Customer(int userId, String username, String email,
                    String password, String phoneNumber, String address) {
        super(userId, username, email, password, "CUSTOMER");
        setPhoneNumber(phoneNumber);
        setAddress(address);
        this.reservations = new ArrayList<>();
    }
}
```

### 3. Method Overriding & Polymorphism
- **Class-hierarchy overriding:** `Customer` overrides `displayUserInfo()` (`@Override`) to extend `super.displayUserInfo()` with customer phone, address, and reservation count. `Reservation` and `ReservationItem` override `toString()`.
- **Interface-based polymorphism:** All four REST controllers (`AuthController`, `SearchController`, `InventoryController`, `ReservationController`) implement `com.sun.net.httpserver.HttpHandler` (`handle(HttpExchange)`). `ApiServer` registers and wraps all of them uniformly via `wrapWithConcurrencyGate(HttpHandler delegate)`.

### 4. Abstraction
- **Service layer** (`AuthService`, `SearchService`, `InventoryService`, `ReservationService`) exposes domain operations (`registerCustomer`, `createReservation`, `approveReservation`) while hiding SQL and HTTP details.
- **Repository layer** (`UserRepository`, `CustomerRepository`, `PharmacyRepository`, `MedicineRepository`, `InventoryRepository`, `ReservationRepository`) abstracts JDBC `Connection`, `PreparedStatement`, and transaction management.

### 5. Constructors & Composition
- **Overloaded constructors:** `User` and `Customer` provide both a full constructor (with password) and a password-free constructor for database-hydrated objects (`this.password = null`). `Reservation` and `ReservationItem` provide both empty constructors (for JDBC mapping) and parameterized constructors.
- **Composition / Aggregation:** `Customer` owns `ArrayList<Reservation>`, `Pharmacy` manages `ArrayList<Medicine>` and `ArrayList<Reservation>`, and `Reservation` composes `List<ReservationItem>` alongside the `ReservationStatus` enum (`PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`).

---

## E. Database Design

Defined in `docs/database-design/schema.sql` across **seven PostgreSQL tables**:

1. **`users`**: Core authentication accounts (`user_id`, `username`, `email`, `password_hash`, `role` in `CUSTOMER`/`PHARMACY`, `created_at`).
2. **`customer_profiles`**: 1-to-1 profile for `CUSTOMER` users (`user_id` FK -> `users`, `phone_number`, `address`).
3. **`pharmacies`**: 1-to-1 pharmacy entity for `PHARMACY` users (`pharmacy_id`, `user_id` FK -> `users`, `pharmacy_name`, `address`, `phone_number`, `email`, `opening_hours`).
4. **`medicines`**: Shared medicine catalog (`medicine_id`, `medicine_name`, `description`, `category`, `manufacturer`).
5. **`inventory`**: Pharmacy-specific stock and pricing (`inventory_id`, `pharmacy_id` FK -> `pharmacies`, `medicine_id` FK -> `medicines`, `price`, `quantity_available`, unique `(pharmacy_id, medicine_id)`).
6. **`reservations`**: Customer reservation headers (`reservation_id`, `customer_id` FK -> `users`, `pharmacy_id` FK -> `pharmacies`, `status`, `created_at`, `updated_at`).
7. **`reservation_items`**: Line items per reservation (`item_id`, `reservation_id` FK -> `reservations`, `medicine_id` FK -> `medicines`, `quantity`, `unit_price` snapshot).

### Safe Stock Deduction on Approval
In `ReservationRepository.approveReservation(...)`:
1. Auto-commit is disabled (`conn.setAutoCommit(false)`).
2. The reservation row is locked with `SELECT status, pharmacy_id FROM reservations WHERE reservation_id = ? FOR UPDATE` and verified to be `PENDING` and owned by the pharmacy.
3. Matching `inventory` rows are locked with `SELECT quantity_available FROM inventory WHERE pharmacy_id = ? AND medicine_id = ? FOR UPDATE`.
4. If any item lacks sufficient stock, the transaction rolls back (`conn.rollback()`) and no stock or status changes.
5. Otherwise, `inventory.quantity_available` is decremented, `reservations.status` is updated to `APPROVED`, and `conn.commit()` persists both atomically.

---

## F. Backend and API

- **Authentication (`AuthController`, `AuthService`, `PasswordUtil`, `TokenService`):**
  - Passwords are hashed with `PBKDF2WithHmacSHA256`, per-user random salt, and constant-time comparison (`MessageDigest.isEqual`).
  - Login/registration returns an HMAC-SHA256 bearer token (`API_TOKEN_SECRET`, default TTL `3600` seconds) encoding `userId`, `role`, `issuedAt`, and `expiresAt`.
- **Role & Ownership Enforcement:**
  - `CUSTOMER` endpoints (`POST /api/reservations`, `GET /api/reservations/customer`, `PATCH /api/reservations/{id}/cancel`) derive `customerId` from the verified token—never from client JSON.
  - `PHARMACY` endpoints (`/api/pharmacy/inventory*`, `POST /api/medicines/catalog`, `GET /api/reservations/pharmacy`, `PATCH /api/reservations/{id}/approve|reject`) derive `pharmacyId` from the authenticated pharmacy owner's `userId`.
- **Reservation Lifecycle:** `PENDING` -> `APPROVED` (by pharmacy, deducts stock), `PENDING` -> `REJECTED` (by pharmacy), or `PENDING` -> `CANCELLED` (by customer).
- **Security & Resource Hardening:**
  - IP-based rate limiting on login and registration (`RateLimiter`).
  - Request body size limits (`HttpHelper`), input length/bounds checks, and CORS header configuration.
  - Bounded `ThreadPoolExecutor` (`ApiExecutorFactory`) + `Semaphore` concurrency gate in `ApiServer` returning `503 Service Unavailable` when saturated.

---

## G. Testing Results

### Automated Verification (Summary & Source of Truth)
Exact latest test counts are maintained in `docs/testing/QA_REPORT.md` so this guide never drifts out of date.
- **Java Maven JUnit 5** (`.\mvnw.cmd "-Dmaven.compiler.release=22" test`): covers controllers, security (`TokenService`, `RateLimiter`, `PasswordUtil`), models, validation, Haversine distance parity, HTTP helper utilities, and isolated database fail-closed safety (`DatabaseConnectionTest`). DB-backed integration tests skip cleanly when no disposable local PostgreSQL test DB is configured.
- **Supabase Edge Function (Deno)** (`deno test supabase/functions/medfinder-api/index.test.ts`): offline mocked coverage of auth, reservations, inventory validation/ownership, `PgError` mapping, nearby bounds/address fallback, PostgREST query escaping, request size limits, and CORS allowlist/`Vary: Origin`.
- **Mobile (`mobile/`)**: `npx tsc --noEmit`, scoped Vitest (`npm test` → `apiConfig.test.ts`), and `node --test` suites (`nearbySearch.test.ts`, `authValidation.test.mjs`, `errorHandling.test.mjs`, Node `>= 22.6`).
- **Core Java OOP Integration Suite** (`com.medfinder.test.Main`): historical `29/29 PASS` in-memory OOP verification.
- **Expo Android Export** (`expo export --platform android`): historical `PASS` (`886` modules).

### Manual Physical-Device Testing (`SM-M135FU` via Expo Go + USB)
- **Verified live on phone:** Welcome screen, Customer & Pharmacy registration/login, Customer dashboard, category search, **Find Nearby Pharmacies** (on-demand GPS location, `5 km` / `10 km` / `25 km` radius chips, **Nearest first** & **Lowest price first** sorting, `distanceKm` display, `Estimated price` & `Estimated stock` labels, GPS-disabled error handling, external **Get Directions** launch in Google Maps), price comparison, reservation creation, reservation history & cancellation, Pharmacy dashboard & live pending badge, reservation details, approve (with verified stock deduction) & reject, catalog search & create medicine, inventory add/price update/stock update/remove, corrected Step 16 inventory back-stack (`popTo`), invalid login error banner, server-unavailable error & `Retry` recovery, logout, and session persistence across app restart (`expo-secure-store`).

---

## H. Known Limitations

1. **Expired/Invalid Token UI Path:** Backend token expiration and invalid-token rejection (`401`) are verified by `TokenServiceTest` (`10/10`) and `ApiIntegrationTest`, but were not separately triggered inside the phone UI while keeping default `3600s` TTL.
2. **Expo Go `Tools` Overlay on Profile Avatar:** In Expo Go development mode, the floating `Tools` icon in the top-right corner overlaps the dashboard profile avatar button. (`CustomerProfileScreen` and `PharmacyProfileScreen` were verified by code inspection; dashboard `Account` cards were verified live.)
3. **Android Emulator Hardware Constraint:** On the 7.7 GB RAM laptop, booting the `MedFinder_API35` Google Play emulator is constrained by low free RAM; physical USB device testing via Expo Go + `adb reverse` is the recommended demo setup.
4. **Prototype Seed Data Limitations:** The seeded dataset (`170` pharmacies, `40` medicines, `1,700` inventory rows) uses real geocoded Addis Ababa coordinates, but prices and stock quantities are simulated prototype estimates (`isEstimated = true`) rather than confirmed live pharmacy inventory, and synthetic prototype accounts (`isPrototype = true`) cannot log in.
5. **Android Permission-Denial Retest via ADB:** On the Samsung Galaxy M13, the GPS-disabled error path was verified live, whereas toggling `Don't allow` in Android App Settings via automated `adb` did not persistently revoke `ACCESS_FINE_LOCATION` (it shares the same `location` error handler).

---

## Live Demonstration Script (Step-by-Step)

> **Pre-demo:** Ensure `.env` (with Supabase credentials and `API_TOKEN_SECRET`) is configured on the demo laptop, and use dedicated demo accounts (never real passwords or secrets on screen).

### Step 1 — Start the Java Backend
- **Do:** From `C:\Users\ZIYAD\Desktop\MedFinder`:
  ```powershell
  .\mvnw.cmd -q compile
  $pgJar = "$env:USERPROFILE\.m2\repository\org\postgresql\postgresql\42.7.4\postgresql-42.7.4.jar"
  $gsonJar = "$env:USERPROFILE\.m2\repository\com\google\code\gson\gson\2.11.0\gson-2.11.0.jar"
  java -cp "target\classes;$pgJar;$gsonJar" com.medfinder.api.ApiServer
  ```
- **Screen:** `MedFinder API server listening on http://127.0.0.1:8080`
- **Explain:** The backend uses Java 25's built-in `HttpServer` (no Spring Boot) and connects to Supabase PostgreSQL over SSL.
- **If it fails:** If `API_TOKEN_SECRET` is missing or `< 32` bytes, set it in `.env` or `$env:API_TOKEN_SECRET`. If DB fails, verify `.env` `DB_*` values with `DatabaseConnection`.

### Step 2 — Verify `/api/health`
- **Do:** In a second PowerShell window:
  ```powershell
  Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/health"
  ```
- **Screen:** `status: UP`, `service: MedFinder API`, `timestamp`.
- **Explain:** Confirms the HTTP server and concurrency gate are live before connecting the phone.
- **If it fails:** Check Step 1 terminal for startup errors or port `8080` conflicts.

### Step 3 — Connect Physical Android Phone via USB Reverse Forwarding
- **Do:** Connect the Samsung phone via USB (USB Debugging ON) and run:
  ```powershell
  adb devices
  adb reverse tcp:8080 tcp:8080
  adb reverse tcp:8081 tcp:8081
  adb reverse --list
  ```
- **Screen:** Device listed as `device`, and both `tcp:8080` and `tcp:8081` forwarding rules shown.
- **Explain:** `adb reverse` tunnels `127.0.0.1:8080` and `127.0.0.1:8081` from the phone to the laptop over USB, keeping the backend safely bound to `127.0.0.1`.
- **If it fails:** Reconnect USB cable, accept the USB debugging RSA prompt on the phone, and re-run `adb reverse`.

### Step 4 — Start Expo and Open MedFinder on the Phone
- **Do:** From `C:\Users\ZIYAD\Desktop\MedFinder\mobile`:
  ```powershell
  $env:EXPO_PUBLIC_API_URL = "http://127.0.0.1:8080"
  npx expo start --localhost --port 8081
  ```
  Then open **Expo Go** on the phone (or run `adb shell am start -a android.intent.action.VIEW -d "exp://127.0.0.1:8081"`).
- **Screen:** MedFinder **Welcome** screen (`Find Medicines Fast`, `Sign In / Register`, `Browse as Customer`).
- **Explain:** Expo Go runs our TypeScript/React Native app and talks to the Java REST API via `http://127.0.0.1:8080`.
- **If it fails:** Re-run `adb reverse tcp:8081 tcp:8081` and reload Expo Go.

### Step 5 — Pharmacy Setup & Inventory Management (First, or Pre-Seeded)
- **Do:** Tap `Sign In / Register` -> `Pharmacy` -> register/sign in a demo pharmacy -> open **Inventory Overview** -> **+ Add Medicine to Inventory** -> create or select a medicine (e.g., `Paracetamol Demo`, category `Painkiller`), set price `45.00` and stock `10`, then update price/stock to show edits. Press **Back** once.
- **Screen:** `Pharmacy Inventory` displays the item with updated price and stock; pressing **Back** returns directly to `Pharmacy Dashboard`.
- **Explain:** Creating a medicine adds to the shared `medicines` table; adding inventory creates a pharmacy-specific `(pharmacy_id, medicine_id)` row.

### Step 6 — Sign Out & Customer Registration / Login
- **Do:** Tap **Sign Out** -> confirm `SIGN OUT`. On **Welcome**, tap `Browse as Customer` -> register or sign in a demo customer.
- **Screen:** **Customer Dashboard** (`Welcome, <username>`, search bar, categories, `My Reservations`, `Account`).
- **Explain:** Demonstrates role separation (`CUSTOMER` vs. `PHARMACY` navigation stacks) and `expo-secure-store` token storage.

### Step 7 — Medicine Search, Find Nearby Pharmacies & Directions
- **Do:**
  1. Open **Search Medicines**, enter `Amoxicillin`, and tap **Search** (ordinary search).
  2. Tap **Find Nearby Pharmacies** and grant foreground location permission when prompted.
  3. Observe distances in km, switch radius chips (`5 km`, `10 km`, `25 km`), and toggle **Nearest first** vs. **Lowest price first**.
  4. Point out the **Estimated price** and **Estimated stock** labels on prototype results, then tap **Get Directions** on a pharmacy card and **Compare Prices**.
- **Screen:** Nearby pharmacies sorted nearest-first with `km` distances and clear prototype estimate labels; **Get Directions** opens Google Maps with the pharmacy's coordinates; **Compare Prices** sorts exact matches lowest-price-first.
- **Explain:** `SearchController` (`GET /api/medicines/nearby`) validates `lat`/`lon`/`radiusKm`, calculates Haversine distances in `InventoryRepository` over real geocoded pharmacy coordinates, and keeps prototype estimates clearly labeled.

### Step 8 — Create a Customer Reservation
- **Do:** Tap **Reserve**, set quantity to `2`, check `Estimated Total`, and tap **Submit Reservation**. Then tap **View My Reservations**.
- **Screen:** Confirmation screen (`PENDING`, Reservation ID, unit price snapshot, total), followed by **My Reservations** showing the `PENDING` card.
- **Explain:** `ReservationRepository` snapshots `unit_price` into `reservation_items` so later price changes do not alter existing reservations.

### Step 9 — Log In as Pharmacy & Approve / Reject Reservation
- **Do:** Sign out Customer, log in as the demo Pharmacy, observe the **Incoming Reservations** badge (`1`), open the reservation, and tap **Approve Reservation** -> `APPROVE`. (Optionally create a second reservation to show **Reject** or Customer **Cancel**.)
- **Screen:** Banner `Reservation approved and inventory updated by the backend.`, status changes to `APPROVED`. Open **Inventory Overview** to show stock decreased by `2`.
- **Explain:** Approval runs inside a JDBC transaction with `SELECT ... FOR UPDATE` row locks so concurrent approvals cannot oversell stock.

### Step 10 — Return to Customer & Verify Updated Status + Logout
- **Do:** Sign out Pharmacy, log back in as the demo Customer, and open **My Reservations**. Finally, tap **Sign Out** -> `SIGN OUT`.
- **Screen:** Reservation card now displays `APPROVED`. After sign-out, the app returns to the Welcome screen and clears stored credentials.
- **Explain:** End-to-end persistence across Supabase PostgreSQL, role-isolated APIs, and clean session teardown.

---

## Instructor Questions & Answers (22 Technical Q&As)

1. **Q: How does MedFinder demonstrate inheritance?**  
   **A:** `Customer extends User` in `com.medfinder.model`. `Customer` inherits `userId`, `username`, `email`, `password`, `role`, `login(...)`, `logout()`, and `updateProfile(...)` via `super(...)`, and adds `phoneNumber`, `address`, `reservations`, and `cancelReservation(...)`.

2. **Q: Why does `User` have two constructors?**  
   **A:** One constructor accepts a password for in-memory/registration flows, while the second password-free constructor (`User(int, String, String, String)`) is used when hydrating `User` or `Customer` from PostgreSQL so `password_hash` is never loaded into `User.password` (`getPassword() == null`).

3. **Q: How is encapsulation enforced in your model classes?**  
   **A:** Fields are `private`, IDs (`userId`, `pharmacyId`, `medicineId`) have no public setters, setters validate non-null/non-blank strings and non-negative prices/quantities, and list getters (`Customer.getReservations()`, `Pharmacy.getMedicines()`, `Pharmacy.getReservations()`) return `new ArrayList<>(...)` defensive copies.

4. **Q: Where is method overriding used?**  
   **A:** `Customer` overrides `User.displayUserInfo()` (`@Override`) using `super.displayUserInfo()` plus customer-specific fields. `Reservation` and `ReservationItem` override `Object.toString()`.

5. **Q: Where do you use interfaces and polymorphism?**  
   **A:** All four REST controllers (`AuthController`, `SearchController`, `InventoryController`, `ReservationController`) implement `com.sun.net.httpserver.HttpHandler`, allowing `ApiServer` to wrap and dispatch them polymorphically through `wrapWithConcurrencyGate(HttpHandler)`.

6. **Q: How do you demonstrate abstraction?**  
   **A:** Controllers delegate to service classes (`AuthService`, `SearchService`, `InventoryService`, `ReservationService`), which delegate to JDBC repositories (`*Repository`). Each layer hides implementation details behind focused public methods.

7. **Q: Why didn't you use Spring Boot?**  
   **A:** By project/instructor requirement, we use Core Java 25 and the JDK's built-in `com.sun.net.httpserver.HttpServer` with Gson `2.11.0` and plain JDBC, which keeps every HTTP, threading, and SQL detail explicit.

8. **Q: Does the hosted mobile app call the Java API directly or the Supabase Edge Function?**  
   **A:** Hosted `preview` and `production` mobile builds call the deployed **Supabase Edge Function (`medfinder-api`)** over HTTPS, which delegates atomic operations to PostgreSQL RPC functions (`service_role` only). The **Core Java 25 `ApiServer`** implements the exact same 23-route contract and runs locally for OOP coursework and USB demo mode. Neither client ever receives database credentials.

9. **Q: Why did you choose Supabase PostgreSQL?**  
   **A:** It provides a managed cloud PostgreSQL 17 instance over SSL with standard JDBC support, `FOR UPDATE` row locking, check constraints, and role-enforcement triggers—accessible from any team member's machine without local DB setup differences.

10. **Q: How are passwords stored and verified?**  
    **A:** `PasswordUtil` hashes passwords using `PBKDF2WithHmacSHA256` with a random per-user salt (`SecureRandom`) and verifies them with constant-time `MessageDigest.isEqual()`. Plaintext passwords and hashes are never returned in API responses.

11. **Q: How does authentication work on protected REST endpoints?**  
    **A:** `AuthController` returns an HMAC-SHA256 signed token from `TokenService`. Protected endpoints extract `Authorization: Bearer <token>`, verify signature, expiration, non-future `issuedAt`, and role (`CUSTOMER` or `PHARMACY`), and derive `userId` strictly from the verified token.

12. **Q: Can a customer approve their own reservation or cancel someone else's?**  
    **A:** No. `ReservationController` checks `auth.getRole()` (`403 Forbidden` for wrong role), and `ReservationRepository` verifies `customer_id = ?` on cancel and `pharmacy_id = ?` on approve/reject inside the locked transaction.

13. **Q: How does `ReservationRepository` prevent overselling stock under concurrent approvals?**  
    **A:** `approveReservation()` sets `autoCommit = false`, locks the reservation row (`SELECT ... FOR UPDATE`), locks each `inventory` row (`SELECT quantity_available ... FOR UPDATE`), verifies sufficient stock, deducts stock, sets status `APPROVED`, and commits—rolling back on any failure.

14. **Q: Why does `reservation_items` store `unit_price`?**  
    **A:** It captures the pharmacy's price at reservation time as a historical snapshot, so later `PATCH /api/pharmacy/inventory/{medicineId}/price` updates do not retroactively change past reservations.

15. **Q: How are `CUSTOMER` and `PHARMACY` accounts separated in the database?**  
    **A:** `users.role` is constrained to `CUSTOMER` or `PHARMACY`. `customer_profiles` links to `CUSTOMER` users and `pharmacies` links to `PHARMACY` users, with schema-level triggers/constraints preventing role mismatches.

16. **Q: What happens if a pharmacy removes a medicine from its inventory?**  
    **A:** `DELETE /api/pharmacy/inventory/{medicineId}` deletes only that pharmacy's row in `inventory`, leaving the shared entry in `medicines` intact for other pharmacies and historical `reservation_items`.

17. **Q: How does the physical phone reach `127.0.0.1:8080` over USB?**  
    **A:** `adb reverse tcp:8080 tcp:8080` (and `8081` for Metro) forwards loopback TCP traffic from the Android device to the host PC over USB, avoiding LAN IP changes and Windows Firewall configuration.

18. **Q: How is the token stored on the mobile device?**  
    **A:** `tokenStorage.ts` stores the token and serialized user info in `expo-secure-store` (Android Keystore-backed encrypted storage), allowing session restoration across app restarts and clearing on `signOut()`.

19. **Q: What happens if the backend is overloaded or down?**  
    **A:** On the Java backend, `ApiServer` uses a bounded `ThreadPoolExecutor` (`ApiExecutorFactory`) and a `Semaphore` concurrency gate that immediately returns `503 Service Unavailable`. On mobile, `apiClient.ts` enforces a 60-second `AbortController` timeout (accommodating cold starts) and maps network/timeout/HTTP errors via the shared `apiErrors.ts` helper for `ErrorBanner` and `Retry` recovery.

20. **Q: What automated and manual tests verify the system?**  
    **A:** 42 JUnit 5 tests (`.\mvnw.cmd test`), 29 OOP integration tests (`com.medfinder.test.Main`), `npx tsc --noEmit` (0 errors), `expo export --platform android` (886 modules), and live end-to-end physical-device testing on a Samsung Galaxy M13 via Expo Go.

21. **Q: What bug was fixed after physical-device testing?**  
    **A:** In `AddInventoryScreen.tsx`, `navigation.navigate('PharmacyInventory')` pushed a duplicate inventory route onto the stack, causing Back to reopen `Add to Inventory`. Changing it to `navigation.popTo('PharmacyInventory')` pops back cleanly and refreshes via `useFocusEffect`.

22. **Q: What are the current known limitations?**  
    **A:** Expired-token handling in the mobile UI was verified by backend tests (`TokenServiceTest`) rather than forced on-device; Expo Go's floating `Tools` overlay overlaps the top-right profile avatar in dev mode; prototype prices and stock quantities are simulated estimates (`isEstimated = true`) rather than live pharmacy feeds; and non-nearby search endpoints do not return `distanceKm`.

---

## Team Presentation Guidance

The six project team members listed in `README.md` are:
1. **Ziyad Darse**
2. **Dawit Shuma**
3. **Asiya Ahmed**
4. **Siyane Tadesse**
5. **Sisay Merga**
6. **Duguma Mekonnen**

*(Note: Individual code authorship is not attributed in the repository documentation; below is a balanced speaking-order suggestion so every member covers a clear technical slice.)*

| Order | Suggested Speaker | Section(s) | Key Focus |
|---|---|---|---|
| 1 | **Member 1 (e.g., Ziyad Darse)** | A. Introduction & C. Architecture | Problem statement, two user roles, Mermaid architecture, why mobile goes through Java |
| 2 | **Member 2 (e.g., Dawit Shuma)** | D. Java OOP Concepts | Encapsulation, `Customer extends User`, overriding, `HttpHandler` polymorphism, composition |
| 3 | **Member 3 (e.g., Asiya Ahmed)** | E. Database Design | 7 PostgreSQL tables, `unit_price` snapshot, `FOR UPDATE` atomic stock deduction |
| 4 | **Member 4 (e.g., Siyane Tadesse)** | F. Backend, REST API & Security | PBKDF2, HMAC-SHA256 tokens, role/ownership checks, rate limiting, `503` overload gate |
| 5 | **Member 5 (e.g., Sisay Merga)** | B. Features & Live Demo (Customer + Pharmacy) | Run USB `adb reverse` + live phone demo (search, compare, reserve, approve, inventory) |
| 6 | **Member 6 (e.g., Duguma Mekonnen)** | G. Testing Results & H. Limitations | `42/42` JUnit, `29/29` OOP tests, `tsc`/Expo export (`886` modules), physical phone results, honest limitations |
