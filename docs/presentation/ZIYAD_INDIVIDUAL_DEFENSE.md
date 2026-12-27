# MedFinder — Individual Technical & Java OOP Defense Guide (Ziyad Darse)

**Role Focus:** Database Specialist + Full Java Backend Understanding  
**Project:** MedFinder (`C:\Users\ZIYAD\Desktop\MedFinder`)

---

## A. My Project Responsibilities

### Documented & Verifiable Facts in the Repository
- You are listed first in `README.md` under **Project Team** (`1. Ziyad Darse`), and the GitHub remote is `Ziyad-Darse/MedFinder`.
- The database layer of MedFinder includes:
  - `docs/database-design/schema.sql`, `docs/database-design/migrations/001_add_prototype_seed_support.sql`, & `docs/database-design/README.md`: 7-table PostgreSQL 17 schema, foreign keys, check constraints, unique indexes, role-enforcement triggers (`CUSTOMER` vs. `PHARMACY`), and additive prototype/coordinate columns (`latitude`, `longitude`, `is_prototype`, `is_estimated`).
  - `src/com/medfinder/tool/PrototypeSeedImporter.java`: Single-transaction, idempotent loader for the 170 geocoded prototype pharmacies, 40 medicines, and 1,700 estimated inventory records.
  - `src/com/medfinder/config/DatabaseConnection.java`: SSL JDBC connection to Supabase PostgreSQL Session Pooler using `.env` / environment variables without hardcoding secrets.
  - `src/com/medfinder/repository/*`: Six JDBC repositories (`UserRepository`, `CustomerRepository`, `PharmacyRepository`, `MedicineRepository`, `InventoryRepository`, `ReservationRepository`) using `PreparedStatement`, transactions, and `SELECT ... FOR UPDATE` row locking.
  - `src/com/medfinder/test/DatabaseIntegrationTest.java` and `src/test/java/com/medfinder/test/TestDatabaseSupport.java`: End-to-end database verification and cleanup.

### Areas to Confirm with Teammates Before the Defense
- Because individual per-file authorship is not tagged inside source files or `README.md`, confirm with your group which specific Java OOP models (`User`, `Customer`, `Pharmacy`, `Medicine`, `Search`, `Reservation`), REST controllers, or React Native screens each teammate wants to claim as their primary contribution so your answers align.

---

## B. Java OOP Explanation (Using Actual MedFinder Code)

### 1. Encapsulation
- **Simple Definition:** Keeping an object's internal data (`private` fields) hidden and forcing all reads/writes through controlled `public` getters and validating setters.
- **MedFinder Example:** `User`, `Medicine`, `Customer`, and `Pharmacy` declare all fields `private`, expose read-only IDs (`getUserId()`, `getPharmacyId()`, `getMedicineId()`), validate inputs in setters, and return defensive copies of lists.
- **Code Excerpt (`User.java` & `Customer.java`):**
  ```java
  public void setEmail(String email) {
      if (email == null || email.trim().isEmpty() || !email.contains("@")) {
          throw new IllegalArgumentException("Email must be a valid non-empty address containing '@'.");
      }
      this.email = email.trim();
  }

  public ArrayList<Reservation> getReservations() {
      return new ArrayList<>(reservations); // defensive copy
  }
  ```
- **Oral Explanation:** *"In MedFinder, no external class can directly mutate `user.email` or `medicine.price` to invalid values like negative numbers or empty strings. Even constructors call the setters (`setEmail`, `setPrice`) so validation runs everywhere, and `getReservations()` returns a copy so callers cannot corrupt the internal `ArrayList`."*

### 2. Inheritance
- **Simple Definition:** Creating a specialized subclass (`extends`) that reuses attributes and methods of a general superclass and adds its own behavior.
- **MedFinder Example:** `Customer extends User` in `com.medfinder.model.Customer`.
- **Code Excerpt (`Customer.java`):**
  ```java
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
- **Oral Explanation:** *"`Customer` is a `User`. Instead of duplicating `userId`, `username`, `email`, `password`, `login()`, `logout()`, and `updateProfile()`, `Customer` inherits them from `User` via `super(...)`, fixes the role to `"CUSTOMER"`, and adds `phoneNumber`, `address`, and reservation management."*

### 3. Abstraction
- **Simple Definition:** Exposing *what* an operation does through clean high-level methods while hiding *how* low-level details (HTTP parsing, SQL, JDBC connections) work.
- **MedFinder Example:** `SearchService` and `ReservationService` abstract business workflows away from `SearchController` / `ReservationController`, while `InventoryRepository` and `ReservationRepository` abstract raw SQL, `PreparedStatement`, and `ResultSet` mapping. `DatabaseConnection` abstracts `.env` loading and SSL JDBC URL assembly behind `DatabaseConnection.getConnection()`.
- **Code Excerpt (`SearchService.java`):**
  ```java
  public ArrayList<MedicineSearchResult> comparePrices(String medicineName) throws SQLException {
      if (isBlank(medicineName)) {
          return new ArrayList<>();
      }
      return inventoryRepository.compareAvailablePrices(medicineName.trim());
  }
  ```
- **Oral Explanation:** *"Controllers never write SQL or manage `Connection` objects. They call a service method like `searchService.comparePrices(name)`, and the repository handles the `JOIN`, `WHERE`, and `ORDER BY` details."*

### 4. Polymorphism
- **Simple Definition:** Treating different concrete objects uniformly through a shared superclass or interface type, where each object executes its own implementation at runtime.
- **MedFinder Example (Genuine):**
  1. **Interface polymorphism:** `AuthController`, `SearchController`, `InventoryController`, and `ReservationController` all implement `com.sun.net.httpserver.HttpHandler`. `ApiServer` wraps all of them uniformly with `wrapWithConcurrencyGate(HttpHandler delegate)` and calls `delegate.handle(exchange)`.
  2. **Subtype polymorphism:** A `Customer` object can be referenced as a `User` (for example, `UserRepository` / `AuthService.login(...)` returns `User`, while `Customer` overrides `displayUserInfo()`).
- **Code Excerpt (`ApiServer.java` & `SearchController.java`):**
  ```java
  // ApiServer registers different controllers through the same HttpHandler interface:
  httpServer.createContext("/api/medicines/search", wrapWithConcurrencyGate(searchController));
  httpServer.createContext("/api/reservations", wrapWithConcurrencyGate(reservationController));
  ```
- **Oral Explanation:** *"`ApiServer` does not need separate concurrency-gate code for each controller because all four controllers implement JDK's `HttpHandler` interface. At runtime, Java dispatches `handle(exchange)` to the specific controller."*

### 5. Method Overriding
- **Simple Definition:** A subclass (or implementing class) provides its own specific implementation of a method already defined in its parent class or interface, marked with `@Override`.
- **MedFinder Example:** `Customer.displayUserInfo()` overrides `User.displayUserInfo()`; `Reservation.toString()` and `ReservationItem.toString()` override `Object.toString()`; every controller overrides `HttpHandler.handle(HttpExchange)`.
- **Code Excerpt (`Customer.java`):**
  ```java
  @Override
  public void displayUserInfo() {
      super.displayUserInfo();
      System.out.println("Phone Number: " + phoneNumber);
      System.out.println("Address: " + address);
      System.out.println("Total Reservations: " + reservations.size());
  }
  ```
- **Oral Explanation:** *"`Customer` reuses `super.displayUserInfo()` to print the base `User` fields, then extends the output with phone, address, and reservation count."*

### 6. Constructors (including Overloading)
- **Simple Definition:** Special methods invoked when creating an object with `new`, responsible for initializing state and enforcing invariants. Overloaded constructors provide multiple ways to initialize an object.
- **MedFinder Example:**
  - `User` and `Customer` have two overloaded constructors: one taking a `password`, and a password-free constructor for database-hydrated objects (`this.password = null`).
  - `Reservation` has a no-arg constructor `Reservation()` (used by JDBC mapping) and `Reservation(int customerId, int pharmacyId)` (chaining via `this()`).
  - `DatabaseConnection` has a `private DatabaseConnection()` constructor to prevent instantiation of a static utility class.
- **Code Excerpt (`User.java`):**
  ```java
  public User(int userId, String username, String email, String role) {
      this.userId = userId;
      setUsername(username);
      setEmail(email);
      this.password = null;
      setRole(role);
  }
  ```
- **Oral Explanation:** *"When we load a `User` or `Customer` from PostgreSQL, we never load `password_hash` into the domain object. Using a dedicated password-free constructor keeps `getPassword() == null` and ensures `login()` returns `false` on hydrated objects."*

### 7. Composition (Has-A Relationships)
- **Simple Definition:** Building complex objects by holding references to other objects rather than inheriting from them.
- **MedFinder Example:**
  - `Customer` **has** `ArrayList<Reservation>`.
  - `Pharmacy` **has** `ArrayList<Medicine>` and `ArrayList<Reservation>`.
  - `Reservation` **has** `List<ReservationItem>` and a `ReservationStatus` enum (`PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`).
  - `SearchService` **has** an `InventoryRepository` (injected via constructor).
- **Code Excerpt (`Reservation.java`):**
  ```java
  private ReservationStatus status;
  private List<ReservationItem> items;
  ```
- **Oral Explanation:** *"`Pharmacy` does not extend `Medicine` or `Reservation`; it composes lists of both. Similarly, `Reservation` composes `ReservationItem` objects and a `ReservationStatus`."*

### 8. Interfaces
- **Simple Definition:** A contract defining method signatures that implementing classes must provide.
- **MedFinder Example:** All four REST controllers implement `com.sun.net.httpserver.HttpHandler`, which defines `void handle(HttpExchange exchange) throws IOException`. (Note: MedFinder's repositories and services are concrete classes rather than custom interfaces—be honest if asked.)
- **Code Excerpt (`ReservationController.java`):**
  ```java
  public class ReservationController implements HttpHandler {
      @Override
      public void handle(HttpExchange exchange) throws IOException { ... }
  }
  ```

---

## C. Database Defense

### 1. Why PostgreSQL / Supabase Was Used
- **Cloud-hosted PostgreSQL 17** over SSL (`DB_SSLMODE=require`) via Supabase Session Pooler means every teammate and demo machine connects to the same verified schema without local database drift.
- PostgreSQL natively supports `GENERATED BY DEFAULT AS IDENTITY`, `TIMESTAMPTZ`, `NUMERIC(10,2)`, `CHECK` constraints, triggers, and pessimistic row-level locking (`SELECT ... FOR UPDATE`).

### 2. Seven-Table Design, Keys & Relationships
1. **`users`** (PK: `user_id`) — Login identity (`username`, `email`, `password_hash`, `role` in `CUSTOMER` / `PHARMACY`, `created_at`).
2. **`customer_profiles`** (PK/FK: `user_id` -> `users.user_id`) — 1-to-1 extension for `CUSTOMER` accounts (`phone_number`, `address`).
3. **`pharmacies`** (PK: `pharmacy_id`, FK: `user_id` -> `users.user_id`, unique) — 1-to-1 pharmacy profile for `PHARMACY` accounts (`pharmacy_name`, `address`, `phone_number`, `email`, `opening_hours`).
4. **`medicines`** (PK: `medicine_id`) — Shared catalog (`medicine_name`, `description`, `category`, `manufacturer`).
5. **`inventory`** (PK: `inventory_id`, FKs: `pharmacy_id` -> `pharmacies`, `medicine_id` -> `medicines`, unique `(pharmacy_id, medicine_id)`) — Many-to-many junction table storing each pharmacy's `price` (`NUMERIC`) and `quantity_available` (`>= 0`).
6. **`reservations`** (PK: `reservation_id`, FKs: `customer_id` -> `users`, `pharmacy_id` -> `pharmacies`) — One customer has many reservations; one pharmacy receives many reservations.
7. **`reservation_items`** (PK: `item_id`, FKs: `reservation_id` -> `reservations`, `medicine_id` -> `medicines`, unique `(reservation_id, medicine_id)`) — One reservation has many line items, each storing `quantity` and a `unit_price` snapshot.

### 3. How Repositories Interact Safely with PostgreSQL
- **Prepared Statements:** Every SQL query uses `conn.prepareStatement(sql)` with `?` placeholders (`ps.setInt`, `ps.setString`, `ps.setBigDecimal`), preventing SQL injection.
- **Transactions:** Multi-step operations (`CustomerRepository.createCustomer`, `PharmacyRepository.createPharmacy`, `ReservationRepository.createReservation`, `approveReservation`, `rejectReservation`, `cancelReservation`) disable auto-commit (`conn.setAutoCommit(false)`), commit on success, and roll back on failure or exception.
- **`SELECT ... FOR UPDATE` & Overselling Prevention (`ReservationRepository.approveReservation`):**
  1. Locks the reservation row (`SELECT status, pharmacy_id FROM reservations WHERE reservation_id = ? FOR UPDATE`) to ensure it exists, belongs to the pharmacy, and is still `PENDING`.
  2. Loads requested `(medicine_id, quantity)` pairs ordered by `medicine_id ASC` (`TreeMap`).
  3. Locks each `inventory` row in ascending `medicine_id` order (`SELECT quantity_available FROM inventory WHERE pharmacy_id = ? AND medicine_id = ? FOR UPDATE`)—ascending order prevents deadlocks when two approvals overlap.
  4. Verifies `quantity_available >= needed` for every item; if any fails, returns `false` and rolls back without changing stock.
  5. Deducts stock (`quantity_available = quantity_available - ?`) and sets reservation status to `'APPROVED'`, then commits.

### 4. Database Integration Tests
- `DatabaseIntegrationTest` and JUnit suites (`ApiIntegrationTest`, `InventoryControllerTest`, `ReservationControllerTest`, `AuthControllerTest`, `SearchControllerTest`) run against the real Supabase database using `TestDatabaseSupport` to create isolated test records and delete them in dependency-safe order afterward.

---

## D. Backend Flow Trace (Mobile -> Java -> PostgreSQL)

### Flow 1: Customer Medicine Search (`GET /api/medicines/search?name=Paracetamol`)
1. **Mobile (`MedicineSearchScreen.tsx` -> `medicineService.ts` -> `apiClient.ts`):** Sends `GET http://127.0.0.1:8080/api/medicines/search?name=Paracetamol` with a 15-second `AbortController` timeout.
2. **USB Tunnel (`adb reverse tcp:8080 tcp:8080`):** Forwards phone `127.0.0.1:8080` to PC `127.0.0.1:8080`.
3. **Server (`ApiServer.java`):** Worker thread from `ApiExecutorFactory` passes the `Semaphore` concurrency gate and dispatches to `SearchController.handle(exchange)`.
4. **Controller (`SearchController.java`):** Validates `GET`, extracts & bounds-checks `name`, calls `searchService.searchByName(name)`.
5. **Service & Repository (`SearchService.java` -> `InventoryRepository.java`):** `searchResultsByName(name)` runs a parameterized `SELECT ... FROM inventory JOIN pharmacies ... JOIN medicines ... WHERE LOWER(medicine_name) LIKE ?` and maps rows to `ArrayList<MedicineSearchResult>`.
6. **Response:** `SearchController` converts results to `MedicineSearchResultDto` list and writes `200 OK` JSON via `HttpHelper.sendJson(...)`.

### Flow 2: Customer Reservation Creation & Pharmacy Approval
1. **Create (`POST /api/reservations`):**
   - Mobile sends `{ pharmacyId, items: [{ medicineId, quantity }] }` with `Authorization: Bearer <customerToken>`.
   - `ReservationController` verifies the token (`TokenService.verifyToken`), checks `role == CUSTOMER`, and takes `customerId` from `auth.getUserId()`.
   - `ReservationService.createReservation(...)` validates IDs, checks customer/pharmacy existence, and calls `ReservationRepository.createReservation(...)`.
   - `ReservationRepository` opens a transaction, looks up each item's current `inventory.price` as `unit_price`, inserts into `reservations` (`PENDING`) and `reservation_items`, and commits.
2. **Approve (`PATCH /api/reservations/{id}/approve`):**
   - Pharmacy taps **Approve Reservation** -> mobile sends `PATCH` with `Authorization: Bearer <pharmacyToken>`.
   - `ReservationController` verifies `role == PHARMACY`, resolves `pharmacyId` from `PharmacyRepository.findByUserId(auth.getUserId())`, and calls `reservationService.approveReservation(reservationId, pharmacyId)`.
   - `ReservationRepository.approveReservation(...)` locks the reservation and inventory rows with `FOR UPDATE`, verifies stock, deducts `quantity_available`, updates status to `APPROVED`, and commits.

---

## E. Challenging Instructor Questions & Answers (26 Q&As)

1. **Q: Why does `Search.java` still exist if you also have `SearchService.java`?**  
   **A:** `Search.java` was built in Stage 1 for in-memory `ArrayList<Pharmacy>` / `Medicine` OOP testing (`Main.java` tests `searchMedicineByName`, `searchByCategory`, and `comparePricesAcrossPharmacies`). `SearchService.java` was added in Stage 6 to query Supabase PostgreSQL across all persisted pharmacies via `InventoryRepository`.  
   *Follow-up: Why not delete `Search.java`?* Keeping it preserves the Stage 1 OOP test suite (`29/29` in `Main.java`) without breaking backward compatibility.

2. **Q: In `User.java`, why is there no `setUserId(int)`?**  
   **A:** Identity fields shouldn't change after object creation (`userId is read-only`). Once assigned by the constructor or database `IDENTITY` column, `getUserId()` exposes it safely without allowing mutation.  
   *Follow-up: How does a database-generated ID get into `User`?* `UserRepository` / `CustomerRepository` reads `RETURNING user_id` from PostgreSQL and passes it into the `User`/`Customer` constructor.

3. **Q: What happens if someone calls `user.login(username, password)` on a `Customer` loaded from PostgreSQL?**  
   **A:** It returns `false` because database-hydrated objects use the password-free constructor where `this.password = null`, and `User.login()` checks `this.password != null` before comparing.  
   *Follow-up: Then how does real authentication work?* `UserRepository.authenticate(...)` queries `password_hash` from `users` and calls `PasswordUtil.verifyPassword(rawPassword, storedHash)`.

4. **Q: Why does `Customer.getReservations()` return `new ArrayList<>(reservations)` instead of `return reservations;`?**  
   **A:** Returning the internal list directly would break encapsulation because external code could call `.clear()` or `.add(null)` and bypass `addReservation()` validation.  
   *Follow-up: Does copying the list copy the `Reservation` objects inside it?* No, it's a shallow copy of the list structure, protecting the internal collection reference.

5. **Q: Why did you separate `users.email` and `pharmacies.email` in the schema?**  
   **A:** `users.email` is the private account login credential (unique across all users), whereas `pharmacies.email` is the pharmacy's public contact email displayed to customers.

6. **Q: How does PostgreSQL prevent a `CUSTOMER` user from owning a `pharmacies` row?**  
   **A:** `docs/database-design/schema.sql` enforces role consistency via schema constraints/triggers checking that `pharmacies.user_id` references a `PHARMACY` user and `customer_profiles.user_id` references a `CUSTOMER` user.

7. **Q: Why is `unit_price` stored in `reservation_items` if `inventory.price` already exists?**  
   **A:** `unit_price` is a price snapshot at the time the reservation was created. If a pharmacy updates `inventory.price` tomorrow, historical reservations keep the price the customer actually agreed to.

8. **Q: What prevents SQL injection in your repositories?**  
   **A:** Every repository uses `PreparedStatement` with `?` parameter binding instead of string concatenation.

9. **Q: Walk me through what happens if two pharmacies or two requests try to approve reservations for the last 2 units of Paracetamol at the same time.**  
   **A:** Both call `ReservationRepository.approveReservation(...)` inside `setAutoCommit(false)`. PostgreSQL's `SELECT quantity_available FROM inventory ... FOR UPDATE` blocks the second transaction until the first commits or rolls back. Once the first commits (`2 -> 0`), the second reads `0 < 2` and rolls back cleanly.

10. **Q: Why do you sort reservation items by `medicine_id ASC` using a `TreeMap` before locking inventory rows?**  
    **A:** If Transaction A locks Medicine 1 then Medicine 2, and Transaction B locks Medicine 2 then Medicine 1, they could deadlock. Locking in ascending `medicine_id` order guarantees a consistent lock acquisition order.

11. **Q: What happens if a customer includes the same `medicineId` twice in one `POST /api/reservations` request?**  
    **A:** `ReservationRepository.createReservation(...)` merges duplicate `medicineId`s (using `Math.addExact` to guard against integer overflow) because `reservation_items` has a unique `(reservation_id, medicine_id)` constraint.

12. **Q: Why does `ReservationController` ignore any `customerId` sent in the JSON body?**  
    **A:** Trusting client-supplied IDs would allow Insecure Direct Object Reference (IDOR) attacks. `ReservationController` extracts `auth.getUserId()` from the HMAC-SHA256 verified `Bearer` token.

13. **Q: What prevents a `CUSTOMER` token from calling `POST /api/pharmacy/inventory`?**  
    **A:** `InventoryController` verifies the token via `TokenService.verifyToken(token)` and rejects any role other than `PHARMACY` with `403 Forbidden`.

14. **Q: How does `TokenService` prevent forged or expired tokens?**  
    **A:** It signs the payload (`userId`, `role`, `issuedAt`, `expiresAt`) using HMAC-SHA256 with `API_TOKEN_SECRET`, verifies the signature in constant time, rejects expired tokens, rejects tokens with future `issuedAt`, and rejects any role outside `CUSTOMER` / `PHARMACY`.

15. **Q: Why is PBKDF2WithHmacSHA256 used instead of SHA-256 for passwords?**  
    **A:** Plain SHA-256 is too fast and vulnerable to brute-force/rainbow-table attacks. `PasswordUtil` uses `PBKDF2WithHmacSHA256` with a unique `SecureRandom` salt per password and key stretching iterations.

16. **Q: What happens if someone tries to brute-force `POST /api/auth/login`?**  
    **A:** `RateLimiter` tracks requests per client IP and route category (default: 5 attempts per 900 seconds) and returns `429 Too Many Requests` when exceeded.

17. **Q: How does `ApiServer` protect itself from running out of threads or memory under heavy HTTP load?**  
    **A:** `ApiExecutorFactory` creates a bounded `ThreadPoolExecutor` (`ArrayBlockingQueue`), and `ApiServer.wrapWithConcurrencyGate` checks `ApiExecutorFactory.isApiWorkerThread()` and a non-blocking `Semaphore.tryAcquire()`, returning `503 Service Unavailable` immediately instead of hanging.

18. **Q: Why did you choose `BigDecimal` in `MedicineSearchResult` and DTOs instead of `double`?**  
    **A:** Monetary values in PostgreSQL use `NUMERIC(10,2)`. `BigDecimal` avoids binary floating-point rounding errors (e.g., `0.1 + 0.2 != 0.3`) when transferring and displaying prices. *(Note: Stage 1 `Medicine.java` still uses `double` for backward compatibility with `Main.java`.)*

19. **Q: Why does `DatabaseConnection` have a `private` constructor?**  
    **A:** All its methods (`getConnection()`, `testConnection()`) are `static` utility methods, so making the constructor `private` prevents unnecessary instantiation.

20. **Q: How does `DatabaseConnection` work when `.env` is present vs. in CI/production?**  
    **A:** `getConfigValue` checks OS/process environment variables first and falls back to reading `.env`, so production environments can inject env vars without a `.env` file.

21. **Q: Why did `AddInventoryScreen` originally have a back-button issue, and how was it fixed?**  
    **A:** Calling `navigation.navigate('PharmacyInventory')` in React Navigation Native Stack v7 pushed a second `PharmacyInventory` screen onto the stack above `AddInventory`. Changing it to `navigation.popTo('PharmacyInventory')` pops back to the existing `PharmacyInventory` screen, and `useFocusEffect` reloads the list.

22. **Q: How does the mobile app persist login sessions securely?**  
    **A:** `tokenStorage.ts` uses `expo-secure-store` (encrypted Android Keystore storage), and `AuthContext.tsx` restores the stored token and user on startup and clears them on `signOut()`.

23. **Q: What happens if `ApiServer` is stopped while the user is browsing on the phone?**  
    **A:** `apiClient.ts` aborts the `fetch` after `15_000` ms (`AbortController`) or catches the connection refusal and surfaces a user-friendly `ErrorBanner` with a `Retry` button—verified live on the Samsung Galaxy M13.

24. **Q: Why does `DELETE /api/pharmacy/inventory/{medicineId}` not delete the medicine from `medicines`?**  
    **A:** `medicines` is a shared catalog referenced by other pharmacies' `inventory` rows and historical `reservation_items` foreign keys. Removing an inventory row only stops *that* pharmacy from selling it.

25. **Q: What is the difference between `Main.java` and the JUnit 5 suite?**  
    **A:** `Main.java` (`29/29`) tests the Stage 1 in-memory OOP classes without needing PostgreSQL or HTTP. The JUnit 5 suite (`42/42` via `.\mvnw.cmd test`) tests `TokenService`, `RateLimiter`, `ApiExecutorFactory`, `ApiServer`, `PrototypeSeedImporter`, and live HTTP + Supabase integration across all controllers.

26. **Q: How does location-aware nearby pharmacy search work end-to-end?**  
    **A:** On mobile, `MedicineSearchScreen` requests foreground GPS permission only when the customer taps **Find Nearby Pharmacies** (`expo-location`), then calls `GET /api/medicines/nearby?name=...&lat=...&lon=...&radiusKm=...` (supporting `5 km`, `10 km`, and `25 km` radius chips). `SearchController` validates `lat` (`[-90, 90]`), `lon` (`[-180, 180]`), and `radiusKm > 0` (returning `400` if invalid, or falling back to `address` when coordinates are omitted). `InventoryRepository` computes Haversine distances in km, excludes `NULL`-coordinate rows safely, sorts by `distanceKm` ascending then `price` ascending, and returns `latitude`, `longitude`, `distanceKm`, `isPrototype`, and `isEstimated` in `MedicineSearchResultDto`. The mobile app supports **Nearest first** / **Lowest price first** sorting and launches Google Maps via React Native `Linking` when **Get Directions** is tapped.

27. **Q: How did migration `001_add_prototype_seed_support.sql` and `PrototypeSeedImporter` handle prototype data safely?**  
    **A:** Migration `001` added `latitude`, `longitude`, `secondary_phone`, `source_url`, `external_id`, and `is_prototype` to `pharmacies`, `is_prototype` to `users` and `medicines` (plus `external_code`), and `is_estimated`/`generated_at` to `inventory` without breaking existing tables. While the `170` Addis Ababa pharmacy locations are real geocoded coordinates, the `40` medicines and `1,700` inventory prices/quantities are simulated prototype estimates (`is_estimated = TRUE`), clearly labeled as **Estimated price** / **Estimated stock** in the mobile UI. Furthermore, `UserRepository.authenticate(...)` checks `if (rs.getBoolean("is_prototype")) return null;` so synthetic prototype accounts can never log in.

28. **Q: If the instructor asks you to add a new field (e.g., `expiryDate`) to medicines, which layers change?**  
    **A:** `schema.sql` (`medicines` table), `Medicine` / `MedicineSearchResult` models, `MedicineDto` / `MedicineSearchResultDto` / `CreateMedicineRequest`, `MedicineRepository` / `InventoryRepository` SQL & row mappers, `InventoryController` / `SearchController`, and the mobile TypeScript types/forms.

---

## F. Practical Code-Reading Exercises (10 Exercises)

1. **Exercise 1 (Inheritance & Constructors):** Open `Customer.java`. Which superclass constructor does `Customer(int, String, String, String, String)` invoke, and what value does `getPassword()` return on that object?
2. **Exercise 2 (Encapsulation):** In `Pharmacy.java`, find `getMedicines()` and `addMedicine(Medicine)`. How do they prevent invalid or external list corruption?
3. **Exercise 3 (Overriding):** In `Customer.java`, what does `displayUserInfo()` do before printing `Phone Number`?
4. **Exercise 4 (Polymorphism & Interfaces):** In `ApiServer.java` and `SearchController.java`, what interface allows `ApiServer` to pass any controller to `wrapWithConcurrencyGate(...)`?
5. **Exercise 5 (JDBC Configuration):** In `DatabaseConnection.java`, what happens if `DB_HOST` is missing from both environment variables and `.env`?
6. **Exercise 6 (Transaction Boundaries):** In `ReservationRepository.java` (`approveReservation`), which line disables auto-commit, and which two outcomes end the transaction?
7. **Exercise 7 (Row Locking & Deadlock Prevention):** In `ReservationRepository.java` (`approveReservation`), why is `ORDER BY medicine_id ASC` used before `FOR UPDATE` on `inventory`?
8. **Exercise 8 (Authorization):** In `ReservationController.java`, how does the server know which `customerId` is creating a reservation on `POST /api/reservations`?
9. **Exercise 9 (Role Enforcement):** In `InventoryController.java`, which role is required for `POST /api/medicines/catalog` and `/api/pharmacy/inventory`?
10. **Exercise 10 (Mobile Navigation):** In `mobile/src/screens/pharmacy/AddInventoryScreen.tsx`, what navigation method is called after `addInventory(...)` succeeds, and why?

---

### Answer Key

1. **Answer 1:** It calls `super(userId, username, email, "CUSTOMER")` (the password-free `User` constructor), which sets `this.password = null`, so `getPassword()` returns `null`.
2. **Answer 2:** `getMedicines()` returns `new ArrayList<>(medicines)` (a defensive copy), and `addMedicine(Medicine)` rejects `null` medicines and duplicate `medicineId`s via `findMedicineById(...)`.
3. **Answer 3:** It calls `super.displayUserInfo()` to print `userId`, `username`, `email`, and `role`.
4. **Answer 4:** `com.sun.net.httpserver.HttpHandler`, which each controller implements and overrides `handle(HttpExchange)`.
5. **Answer 5:** `validateRequired("DB_HOST", host)` throws an `IllegalStateException` (caught and reported cleanly by `testConnection()`).
6. **Answer 6:** `conn.setAutoCommit(false)` disables auto-commit; `conn.commit()` runs if `approved == true`, otherwise `conn.rollback()` (or `rollbackQuietly(conn)` on exception).
7. **Answer 7:** Sorting by `medicine_id ASC` ensures every concurrent approval locks `inventory` rows in the same deterministic order, preventing deadlocks.
8. **Answer 8:** From `auth.getUserId()`, which comes from `TokenService.verifyToken(token)` on the `Authorization: Bearer <token>` header (never from the JSON body).
9. **Answer 9:** `PHARMACY` role only (`CUSTOMER` tokens are rejected with `403 Forbidden`).
10. **Answer 10:** `navigation.popTo('PharmacyInventory')`, which pops back to the existing `PharmacyInventory` screen (removing `MedicineCatalog` and `AddInventory` from the back stack) and triggers `useFocusEffect` to refresh inventory.
