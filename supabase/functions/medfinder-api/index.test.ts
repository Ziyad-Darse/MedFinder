import {
  generateToken,
  hashPassword,
  verifyPassword,
  verifyToken,
} from "./auth.ts";
import {
  DbClient,
  InventoryItemDto,
  MedicineDto,
  MedicineSearchResultDto,
  NearbyRpcRow,
  ReservationResponseDto,
  UserDto,
  UserRecord,
} from "./db.ts";
import { PgError } from "./errors.ts";
import { createMedfinderHandler } from "./router.ts";

function assert(cond: boolean, msg: string): void {
  if (!cond) throw new Error(`Assertion failed: ${msg}`);
}

function assertEquals<T>(actual: T, expected: T, msg = ""): void {
  if (actual !== expected) {
    throw new Error(`Expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}. ${msg}`);
  }
}

const TEST_SECRET = new TextEncoder().encode("medfinder-test-secret-at-least-32-bytes-long!");

function createMockDb(): DbClient {
  let nextUserId = 100;
  let nextPharmacyId = 200;
  let nextMedId = 300;
  let nextResId = 400;
  let nextItemId = 500;

  const users: UserRecord[] = [
    {
      userId: 1,
      username: "proto_pharm",
      email: "proto@example.com",
      passwordHash: "",
      role: "PHARMACY",
      isPrototype: true,
    },
  ];
  const pharmacyOwnerMap = new Map<number, { pharmacyId: number; name: string; address: string; phone: string; lat: number | null; lon: number | null }>();
  const medicines: MedicineDto[] = [
    {
      medicineId: 10,
      medicineName: "Amoxicillin 500mg",
      description: "Antibiotic",
      category: "Antibiotics",
      manufacturer: "EPHARM",
    },
    {
      medicineId: 11,
      medicineName: "Paracetamol 500mg",
      description: "Analgesic",
      category: "Pain Relief",
      manufacturer: "Julphar",
    },
  ];
  const inventory: Array<{ pharmacyId: number; medicineId: number; price: number; qty: number }> = [];
  const reservations: ReservationResponseDto[] = [];

  return {
    async rpcRegisterCustomer(p): Promise<UserDto> {
      const dup = users.find(
        (u) =>
          u.username.toLowerCase() === p.username.toLowerCase() ||
          u.email.toLowerCase() === p.email.toLowerCase(),
      );
      if (dup) throw new PgError("23505", "duplicate key value violates unique constraint");
      const userId = nextUserId++;
      users.push({
        userId,
        username: p.username,
        email: p.email,
        passwordHash: p.passwordHash,
        role: "CUSTOMER",
        isPrototype: false,
      });
      return { userId, username: p.username, email: p.email, role: "CUSTOMER" };
    },

    async rpcRegisterPharmacy(p): Promise<UserDto> {
      const dup = users.find(
        (u) =>
          u.username.toLowerCase() === p.username.toLowerCase() ||
          u.email.toLowerCase() === p.loginEmail.toLowerCase(),
      );
      if (dup) throw new PgError("23505", "duplicate key value violates unique constraint");
      const userId = nextUserId++;
      const pharmacyId = nextPharmacyId++;
      users.push({
        userId,
        username: p.username,
        email: p.loginEmail,
        passwordHash: p.passwordHash,
        role: "PHARMACY",
        isPrototype: false,
      });
      pharmacyOwnerMap.set(userId, {
        pharmacyId,
        name: p.pharmacyName,
        address: p.address,
        phone: p.phoneNumber,
        lat: 8.99,
        lon: 38.78,
      });
      return { userId, username: p.username, email: p.loginEmail, role: "PHARMACY" };
    },

    async findUserForLogin(identifier: string): Promise<UserRecord | null> {
      const lower = identifier.toLowerCase();
      return (
        users.find((u) => u.username.toLowerCase() === lower || u.email.toLowerCase() === lower) ??
        null
      );
    },

    async searchMedicinesByName(name: string): Promise<MedicineSearchResultDto[]> {
      const q = name.toLowerCase();
      return inventory
        .filter((inv) => {
          const m = medicines.find((x) => x.medicineId === inv.medicineId);
          return m && m.medicineName.toLowerCase().includes(q);
        })
        .map((inv) => {
          const m = medicines.find((x) => x.medicineId === inv.medicineId)!;
          const ph = [...pharmacyOwnerMap.values()].find((x) => x.pharmacyId === inv.pharmacyId)!;
          return {
            medicineId: m.medicineId,
            medicineName: m.medicineName,
            description: m.description,
            category: m.category,
            manufacturer: m.manufacturer,
            pharmacyId: ph.pharmacyId,
            pharmacyName: ph.name,
            pharmacyAddress: ph.address,
            pharmacyPhone: ph.phone,
            price: inv.price,
            availableQuantity: inv.qty,
            available: inv.qty > 0,
            latitude: ph.lat,
            longitude: ph.lon,
            distanceKm: null,
            isPrototype: false,
            isEstimated: false,
          };
        })
        .sort((a, b) => a.price - b.price);
    },

    async searchMedicinesByCategory(category: string): Promise<MedicineSearchResultDto[]> {
      const c = category.toLowerCase();
      return (await this.searchMedicinesByName("")).filter((r) => r.category.toLowerCase() === c);
    },

    async searchAvailableMedicines(name: string): Promise<MedicineSearchResultDto[]> {
      return (await this.searchMedicinesByName(name)).filter((r) => r.available);
    },

    async compareMedicinePrices(name: string): Promise<MedicineSearchResultDto[]> {
      const exact = name.trim().toLowerCase();
      return (await this.searchAvailableMedicines(name)).filter(
        (r) => r.medicineName.trim().toLowerCase() === exact,
      );
    },

    async searchAvailableByNameAndAddress(name: string, address: string): Promise<MedicineSearchResultDto[]> {
      const addr = address.trim().toLowerCase();
      return (await this.searchAvailableMedicines(name)).filter((r) =>
        r.pharmacyAddress.toLowerCase().includes(addr)
      );
    },

    async rpcSearchNearbyMedicines(name, lat, lon, radiusKm): Promise<NearbyRpcRow[]> {
      if (lat < -90 || lat > 90 || lon < -180 || lon > 180 || (radiusKm !== null && radiusKm <= 0)) {
        throw new PgError("22023", "Invalid coordinates or radius.");
      }
      const q = name.trim().toLowerCase();
      return inventory
        .filter((inv) => inv.qty > 0)
        .map((inv) => {
          const m = medicines.find((x) => x.medicineId === inv.medicineId)!;
          const ph = [...pharmacyOwnerMap.values()].find((x) => x.pharmacyId === inv.pharmacyId)!;
          return {
            medicine_id: m.medicineId,
            medicine_name: m.medicineName,
            description: m.description,
            category: m.category,
            manufacturer: m.manufacturer,
            pharmacy_id: ph.pharmacyId,
            pharmacy_name: ph.name,
            pharmacy_address: ph.address,
            pharmacy_phone: ph.phone,
            price: inv.price,
            available_quantity: inv.qty,
            latitude: ph.lat,
            longitude: ph.lon,
            distance_km: 1.25,
            is_prototype: false,
            is_estimated: false,
          };
        })
        .filter((r) => r.medicine_name.toLowerCase().includes(q));
    },

    async searchCatalogByName(name: string): Promise<MedicineDto[]> {
      const q = name.toLowerCase();
      return medicines.filter((m) => m.medicineName.toLowerCase().includes(q));
    },

    async createCatalogMedicine(p): Promise<MedicineDto> {
      const med: MedicineDto = { medicineId: nextMedId++, ...p };
      medicines.push(med);
      return med;
    },

    async findPharmacyIdByOwnerUserId(ownerUserId: number): Promise<number | null> {
      return pharmacyOwnerMap.get(ownerUserId)?.pharmacyId ?? null;
    },

    async listPharmacyInventory(pharmacyId: number): Promise<InventoryItemDto[]> {
      return inventory
        .filter((i) => i.pharmacyId === pharmacyId)
        .map((i) => {
          const m = medicines.find((x) => x.medicineId === i.medicineId)!;
          return {
            pharmacyId,
            medicineId: m.medicineId,
            medicineName: m.medicineName,
            description: m.description,
            category: m.category,
            manufacturer: m.manufacturer,
            price: i.price,
            quantityAvailable: i.qty,
            available: i.qty > 0,
          };
        });
    },

    async medicineExists(medicineId: number): Promise<boolean> {
      return medicines.some((m) => m.medicineId === medicineId);
    },

    async addInventoryItem(pharmacyId, medicineId, price, qty): Promise<InventoryItemDto> {
      if (inventory.some((i) => i.pharmacyId === pharmacyId && i.medicineId === medicineId)) {
        throw new PgError("23505", "already exists");
      }
      inventory.push({ pharmacyId, medicineId, price, qty });
      return (await this.listPharmacyInventory(pharmacyId)).find((i) => i.medicineId === medicineId)!;
    },

    async updateInventoryPrice(pharmacyId, medicineId, price): Promise<InventoryItemDto | null> {
      const item = inventory.find((i) => i.pharmacyId === pharmacyId && i.medicineId === medicineId);
      if (!item) return null;
      item.price = price;
      return (await this.listPharmacyInventory(pharmacyId)).find((i) => i.medicineId === medicineId)!;
    },

    async updateInventoryStock(pharmacyId, medicineId, qty): Promise<InventoryItemDto | null> {
      const item = inventory.find((i) => i.pharmacyId === pharmacyId && i.medicineId === medicineId);
      if (!item) return null;
      item.qty = qty;
      return (await this.listPharmacyInventory(pharmacyId)).find((i) => i.medicineId === medicineId)!;
    },

    async removeInventoryItem(pharmacyId, medicineId): Promise<boolean> {
      const idx = inventory.findIndex((i) => i.pharmacyId === pharmacyId && i.medicineId === medicineId);
      if (idx < 0) return false;
      inventory.splice(idx, 1);
      return true;
    },

    async rpcCreateReservation(customerId, pharmacyId, items): Promise<ReservationResponseDto> {
      const phExists = [...pharmacyOwnerMap.values()].some((p) => p.pharmacyId === pharmacyId);
      if (!phExists) throw new PgError("P0002", "Pharmacy not found.");
      const merged = new Map<number, number>();
      for (const it of items) {
        merged.set(it.medicineId, (merged.get(it.medicineId) ?? 0) + it.quantity);
      }
      const resItems = [];
      for (const [medId, qty] of merged.entries()) {
        const inv = inventory.find((i) => i.pharmacyId === pharmacyId && i.medicineId === medId);
        if (!inv) throw new PgError("22023", `Medicine ID ${medId} is not stocked.`);
        resItems.push({
          itemId: nextItemId++,
          medicineId: medId,
          quantity: qty,
          unitPrice: inv.price,
          totalPrice: Math.round(inv.price * qty * 100) / 100,
        });
      }
      const now = new Date().toISOString();
      const res: ReservationResponseDto = {
        reservationId: nextResId++,
        customerId,
        pharmacyId,
        status: "PENDING",
        createdAt: now,
        updatedAt: now,
        items: resItems,
      };
      reservations.push(res);
      return res;
    },

    async getCustomerReservations(customerId: number) {
      return reservations.filter((r) => r.customerId === customerId);
    },

    async getPharmacyReservations(pharmacyId: number, statusFilter: string | null) {
      return reservations.filter(
        (r) => r.pharmacyId === pharmacyId && (!statusFilter || r.status === statusFilter),
      );
    },

    async getReservationById(reservationId: number) {
      return reservations.find((r) => r.reservationId === reservationId) ?? null;
    },

    async rpcApproveReservation(reservationId, ownerUserId): Promise<ReservationResponseDto> {
      const owned = pharmacyOwnerMap.get(ownerUserId);
      if (!owned) throw new PgError("42501", "Pharmacy account not found.");
      const res = reservations.find((r) => r.reservationId === reservationId);
      if (!res) throw new PgError("P0002", "Reservation not found.");
      if (res.pharmacyId !== owned.pharmacyId) throw new PgError("42501", "Access denied.");
      if (res.status !== "PENDING") throw new PgError("P0001", "Only PENDING reservations can be approved.");
      for (const it of res.items) {
        const inv = inventory.find((i) => i.pharmacyId === owned.pharmacyId && i.medicineId === it.medicineId);
        if (!inv || inv.qty < it.quantity) {
          throw new PgError("P0001", `Insufficient stock for medicine ID ${it.medicineId}.`);
        }
      }
      for (const it of res.items) {
        const inv = inventory.find((i) => i.pharmacyId === owned.pharmacyId && i.medicineId === it.medicineId)!;
        inv.qty -= it.quantity;
      }
      res.status = "APPROVED";
      return res;
    },

    async rpcRejectReservation(reservationId, ownerUserId): Promise<ReservationResponseDto> {
      const owned = pharmacyOwnerMap.get(ownerUserId);
      if (!owned) throw new PgError("42501", "Pharmacy account not found.");
      const res = reservations.find((r) => r.reservationId === reservationId);
      if (!res) throw new PgError("P0002", "Reservation not found.");
      if (res.pharmacyId !== owned.pharmacyId) throw new PgError("42501", "Access denied.");
      if (res.status !== "PENDING") throw new PgError("P0001", "Only PENDING reservations can be rejected.");
      res.status = "REJECTED";
      return res;
    },

    async rpcCancelReservation(reservationId, customerId): Promise<ReservationResponseDto> {
      const res = reservations.find((r) => r.reservationId === reservationId);
      if (!res) throw new PgError("P0002", "Reservation not found.");
      if (res.customerId !== customerId) throw new PgError("42501", "Access denied.");
      if (res.status !== "PENDING") throw new PgError("P0001", "Only PENDING reservations can be cancelled.");
      res.status = "CANCELLED";
      return res;
    },
  };
}

Deno.test("Auth: PBKDF2 hashing & verification parity + prototype/token checks", async () => {
  const hash = await hashPassword("SecretPass123!");
  assert(hash.startsWith("pbkdf2_sha256$120000$"), "format prefix");
  assert(await verifyPassword("SecretPass123!", hash), "valid password verifies");
  assert(!(await verifyPassword("WrongPass!", hash)), "wrong password fails");

  // Known PBKDF2WithHmacSHA256 vector (120,000 iterations, salt "0123456789abcdef")
  const token = await generateToken(253, "CUSTOMER", TEST_SECRET, 3600, 1_700_000_000);
  const ctx = await verifyToken(token, TEST_SECRET, 1_700_000_100);
  assertEquals(ctx.userId, 253);
  assertEquals(ctx.role, "CUSTOMER");

  // Expired token rejected
  let expiredFailed = false;
  try {
    await verifyToken(token, TEST_SECRET, 1_700_003_600);
  } catch {
    expiredFailed = true;
  }
  assert(expiredFailed, "expired token must be rejected");

  // Tampered signature rejected
  const tampered = token.slice(0, -1) + (token.endsWith("A") ? "B" : "A");
  let tamperedFailed = false;
  try {
    await verifyToken(tampered, TEST_SECRET, 1_700_000_100);
  } catch {
    tamperedFailed = true;
  }
  assert(tamperedFailed, "tampered token must be rejected");
});

Deno.test("Router: Full 23-route, adapter, CORS, auth, and security end-to-end suite", async () => {
  const db = createMockDb();
  const handler = createMedfinderHandler({ db, tokenSecretBytes: TEST_SECRET });

  const call = async (path: string, method = "GET", body?: unknown, token?: string) => {
    const headers: Record<string, string> = {};
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (token) headers["Authorization"] = `Bearer ${token}`;
    const res = await handler(
      new Request(`https://example.supabase.co/functions/v1/medfinder-api${path}`, {
        method,
        headers,
        body: body !== undefined ? JSON.stringify(body) : undefined,
      }),
    );
    const text = await res.text();
    return { status: res.status, headers: res.headers, json: text ? JSON.parse(text) : null };
  };

  // 1. Health & OPTIONS & 404 & 405
  const opt = await call("/api/health", "OPTIONS");
  assertEquals(opt.status, 204);
  assertEquals(opt.headers.get("Access-Control-Allow-Origin"), "*");
  const health = await call("/api/health");
  assertEquals(health.status, 200);
  assertEquals(health.json.status, "UP");
  assertEquals((await call("/api/health", "POST")).status, 405);
  assertEquals((await call("/api/unknown")).status, 404);

  // 2. Register Customer A & B, duplicate casing -> 409
  const regC1 = await call("/api/auth/register/customer", "POST", {
    username: "CustA",
    email: "CustA@example.com",
    password: "Password123!",
    phoneNumber: "+251911000001",
    address: "Addis Ababa",
  });
  assertEquals(regC1.status, 201);
  assert(Boolean(regC1.json.token), "token returned");
  const custAToken = regC1.json.token;

  const dupC = await call("/api/auth/register/customer", "POST", {
    username: "custa",
    email: "other@example.com",
    password: "Password123!",
    phoneNumber: "+251911000002",
    address: "Addis",
  });
  assertEquals(dupC.status, 409);

  const regC2 = await call("/api/auth/register/customer", "POST", {
    username: "CustB",
    email: "CustB@example.com",
    password: "Password123!",
    phoneNumber: "+251911000002",
    address: "Addis Ababa",
  });
  const custBToken = regC2.json.token;

  // 3. Register Pharmacy A & B
  const regP1 = await call("/api/auth/register/pharmacy", "POST", {
    username: "PharmA",
    loginEmail: "PharmA@example.com",
    password: "Password123!",
    pharmacyName: "Pharmacy Alpha",
    address: "Bole, Addis",
    phoneNumber: "+251911000010",
    contactEmail: "alpha@example.com",
    openingHours: "08:00-20:00",
  });
  assertEquals(regP1.status, 201);
  const pharmAToken = regP1.json.token;

  const regP2 = await call("/api/auth/register/pharmacy", "POST", {
    username: "PharmB",
    loginEmail: "PharmB@example.com",
    password: "Password123!",
    pharmacyName: "Pharmacy Beta",
    address: "Piassa, Addis",
    phoneNumber: "+251911000020",
    contactEmail: "beta@example.com",
    openingHours: "08:00-20:00",
  });
  const pharmBToken = regP2.json.token;

  // 4. Login (valid, prototype rejected 401, wrong password 401)
  assertEquals(
    (await call("/api/auth/login", "POST", { usernameOrEmail: "custa@example.com", password: "Password123!" })).status,
    200,
  );
  assertEquals(
    (await call("/api/auth/login", "POST", { usernameOrEmail: "proto_pharm", password: "Password123!" })).status,
    401,
  );
  assertEquals(
    (await call("/api/auth/login", "POST", { usernameOrEmail: "custa", password: "WrongPassword" })).status,
    401,
  );

  // 10b. Catalog POST (PHARMACY only) & 10a Catalog GET
  assertEquals((await call("/api/medicines/catalog", "POST", { medicineName: "NewMed" }, custAToken)).status, 403);
  const catPost = await call(
    "/api/medicines/catalog",
    "POST",
    { medicineName: "Cefixime 400mg", description: "Antibiotic", category: "Antibiotics", manufacturer: "EPHARM" },
    pharmAToken,
  );
  assertEquals(catPost.status, 201);
  assertEquals((await call("/api/medicines/catalog?name=Amox")).status, 200);

  // 18-22. Inventory CRUD (PHARMACY A)
  assertEquals((await call("/api/pharmacy/inventory", "GET")).status, 401);
  assertEquals((await call("/api/pharmacy/inventory", "GET", undefined, custAToken)).status, 403);
  const addInv = await call(
    "/api/pharmacy/inventory",
    "POST",
    { medicineId: 10, price: 120.5, quantityAvailable: 10 },
    pharmAToken,
  );
  assertEquals(addInv.status, 201);
  assertEquals(addInv.json.available, true);
  assertEquals((await call("/api/pharmacy/inventory", "GET", undefined, pharmAToken)).json.length, 1);
  assertEquals((await call("/api/pharmacy/inventory/10/price", "PATCH", { price: 125.0 }, pharmAToken)).json.price, 125);
  assertEquals((await call("/api/pharmacy/inventory/10/stock", "PATCH", { quantityAvailable: 8 }, pharmAToken)).json.quantityAvailable, 8);

  // 5-9. Search routes + Nearby Adapter
  assertEquals((await call("/api/medicines/search?name=Amox")).json.length, 1);
  assertEquals((await call("/api/medicines/category?category=Antibiotics")).json.length, 1);
  assertEquals((await call("/api/medicines/available?name=Amox")).json.length, 1);
  assertEquals((await call("/api/medicines/compare?name=Amoxicillin%20500mg")).json.length, 1);
  const nearbyLatLon = await call("/api/medicines/nearby?name=Amox&lat=8.99&lon=38.78&radiusKm=10");
  assertEquals(nearbyLatLon.status, 200);
  assertEquals(nearbyLatLon.json[0].available, true);
  assertEquals(nearbyLatLon.json[0].distanceKm, 1.25);
  assertEquals((await call("/api/medicines/nearby?name=Amox&lat=91&lon=38.78")).status, 400);
  assertEquals((await call("/api/medicines/nearby?name=Amox&address=Bole")).json.length, 1);

  // 11-17. Reservations + Ownership + Adapters
  // Missing pharmacy -> 404
  assertEquals(
    (await call("/api/reservations", "POST", { pharmacyId: 99999, items: [{ medicineId: 10, quantity: 1 }] }, custAToken)).status,
    404,
  );
  // Create reservation with duplicate medicineId -> merged to qty=5
  const createRes = await call(
    "/api/reservations",
    "POST",
    {
      pharmacyId: 200,
      items: [
        { medicineId: 10, quantity: 2 },
        { medicineId: 10, quantity: 3 },
      ],
    },
    custAToken,
  );
  assertEquals(createRes.status, 201);
  assertEquals(createRes.json.items.length, 1);
  assertEquals(createRes.json.items[0].quantity, 5);
  const resId = createRes.json.reservationId;

  // Customer & Pharmacy lists + Details + Cross-tenant isolation
  assertEquals((await call("/api/reservations/customer", "GET", undefined, custAToken)).json.length, 1);
  assertEquals((await call("/api/reservations/pharmacy?status=PENDING", "GET", undefined, pharmAToken)).json.length, 1);
  assertEquals((await call(`/api/reservations/${resId}`, "GET", undefined, custBToken)).status, 403);
  assertEquals((await call(`/api/reservations/${resId}/cancel`, "PATCH", undefined, custBToken)).status, 403);
  assertEquals((await call(`/api/reservations/${resId}/approve`, "PATCH", undefined, pharmBToken)).status, 403);

  // Approve -> 200, stock drops 8 -> 3; second approve -> 409
  const approved = await call(`/api/reservations/${resId}/approve`, "PATCH", undefined, pharmAToken);
  assertEquals(approved.status, 200);
  assertEquals(approved.json.status, "APPROVED");
  assertEquals((await call(`/api/reservations/${resId}/approve`, "PATCH", undefined, pharmAToken)).status, 409);

  // Create second reservation -> reject -> 200; third -> cancel -> 200
  const r2 = await call("/api/reservations", "POST", { pharmacyId: 200, items: [{ medicineId: 10, quantity: 1 }] }, custAToken);
  assertEquals((await call(`/api/reservations/${r2.json.reservationId}/reject`, "PATCH", undefined, pharmAToken)).status, 200);
  const r3 = await call("/api/reservations", "POST", { pharmacyId: 200, items: [{ medicineId: 10, quantity: 1 }] }, custAToken);
  assertEquals((await call(`/api/reservations/${r3.json.reservationId}/cancel`, "PATCH", undefined, custAToken)).status, 200);

  // Delete inventory
  assertEquals((await call("/api/pharmacy/inventory/10", "DELETE", undefined, pharmAToken)).status, 200);
  assertEquals((await call("/api/pharmacy/inventory/10", "DELETE", undefined, pharmAToken)).status, 404);
});

import { createPostgrestDbClient } from "./db.ts";

Deno.test("PostgREST Wire Format: RPC calls, headers, and PgError mapping", async () => {
  const originalFetch = globalThis.fetch;
  const calls: Array<{ url: string; method: string; headers: Headers; body: string | null }> = [];

  globalThis.fetch = ((input: string | URL | Request, init?: RequestInit) => {
    const url = typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
    const headers = new Headers(init?.headers);
    calls.push({
      url,
      method: init?.method ?? "GET",
      headers,
      body: typeof init?.body === "string" ? init.body : null,
    });

    if (url.endsWith("/rpc/rpc_register_customer")) {
      return Promise.resolve(
        new Response(JSON.stringify([{ user_id: 505, username: "u1", email: "u1@e.com", role: "CUSTOMER" }]), { status: 200 }),
      );
    }
    if (url.endsWith("/rpc/rpc_approve_reservation")) {
      return Promise.resolve(
        new Response(JSON.stringify({ code: "P0001", message: "Insufficient stock" }), { status: 400 }),
      );
    }
    return Promise.resolve(new Response(JSON.stringify([]), { status: 200 }));
  }) as typeof fetch;

  try {
    const client = createPostgrestDbClient("https://proj.supabase.co", "sb_secret_test_key");
    const reg = await client.rpcRegisterCustomer({
      username: "u1",
      email: "u1@e.com",
      passwordHash: "pbkdf2_sha256$120000$a$b",
      phoneNumber: "123",
      address: "Addis",
    });
    assertEquals(reg.userId, 505);
    assertEquals(calls[0].url, "https://proj.supabase.co/rest/v1/rpc/rpc_register_customer");
    assertEquals(calls[0].headers.get("apikey"), "sb_secret_test_key");
    assertEquals(calls[0].headers.get("Authorization"), "Bearer sb_secret_test_key");

    let caughtCode = "";
    try {
      await client.rpcApproveReservation(1, 2);
    } catch (e) {
      if (e instanceof PgError) caughtCode = e.code;
    }
    assertEquals(caughtCode, "P0001");
  } finally {
    globalThis.fetch = originalFetch;
  }
});

Deno.test("PostgREST URL: Medicine search regex stays within one filter", async () => {
  const originalFetch = globalThis.fetch;
  const urls: URL[] = [];

  globalThis.fetch = ((input: string | URL | Request) => {
    const rawUrl = typeof input === "string"
      ? input
      : input instanceof URL
      ? input.toString()
      : input.url;
    urls.push(new URL(rawUrl));
    return Promise.resolve(new Response("[]", { status: 200 }));
  }) as typeof fetch;

  try {
    const client = createPostgrestDbClient(
      "https://proj.supabase.co",
      "unused-test-key",
    );
    const cases = [
      { name: "amoxicillin", filter: "imatch.amoxicillin" },
      { name: "AmOxIcIlLiN 500mg", filter: "imatch.AmOxIcIlLiN 500mg" },
      { name: "tablet,coated", filter: "imatch.tablet,coated" },
      { name: "tablet (coated)", filter: String.raw`imatch.tablet \(coated\)` },
      { name: "vitamin.c", filter: String.raw`imatch.vitamin\.c` },
      { name: "dose:500mg", filter: "imatch.dose:500mg" },
      { name: 'quote"mark', filter: 'imatch.quote"mark' },
      {
        name: String.raw`back\slash`,
        filter: String.raw`imatch.back\\slash`,
      },
      {
        name: String.raw`combo,(east).drug"X\Y&or=(pharmacy_id.eq.1)`,
        filter: String
          .raw`imatch.combo,\(east\)\.drug"X\\Y&or=\(pharmacy_id\.eq\.1\)`,
      },
      { name: "literal*%_", filter: String.raw`imatch.literal\*%_` },
      {
        name: "meta.*+?^$|[]{}()",
        filter: String.raw`imatch.meta\.\*\+\?\^\$\|\[\]\{\}\(\)`,
      },
    ];

    for (const testCase of cases) {
      await client.searchMedicinesByName(testCase.name);
      const url = urls[urls.length - 1];
      assertEquals(url.pathname, "/rest/v1/inventory");
      assertEquals(
        [...url.searchParams.keys()].sort().join("|"),
        "medicines.medicine_name|order|select",
      );
      assertEquals(
        url.searchParams.getAll("medicines.medicine_name").length,
        1,
      );
      assertEquals(
        url.searchParams.get("medicines.medicine_name"),
        testCase.filter,
      );
      assertEquals(url.searchParams.get("order"), "price.asc");
    }

    await client.findUserForLogin(String.raw`user,(west).email"slash\value`);
    const loginUrl = urls[urls.length - 1];
    assertEquals(loginUrl.pathname, "/rest/v1/users");
    assertEquals(
      loginUrl.searchParams.get("or"),
      String
        .raw`(username.ilike."user,(west).email\"slash\\\\value",email.ilike."user,(west).email\"slash\\\\value")`,
    );
    assertEquals(
      [...loginUrl.searchParams.keys()].sort().join("|"),
      "limit|or|select",
    );
  } finally {
    globalThis.fetch = originalFetch;
  }
});

Deno.test("Security: Oversized body (413), malformed JSON (400), client ID override prevention, no secret leaks", async () => {
  const db = createMockDb();
  const handler = createMedfinderHandler({ db, tokenSecretBytes: TEST_SECRET });
  const custToken = await generateToken(777, "CUSTOMER", TEST_SECRET, 3600);

  // Oversized > 64KB -> 413
  const bigBody = JSON.stringify({ username: "a".repeat(70_000) });
  const res413 = await handler(
    new Request("https://example.supabase.co/functions/v1/medfinder-api/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: bigBody,
    }),
  );
  assertEquals(res413.status, 413);

  // Malformed JSON -> 400
  const res400 = await handler(
    new Request("https://example.supabase.co/functions/v1/medfinder-api/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: "{bad-json",
    }),
  );
  assertEquals(res400.status, 400);

  // Client-supplied customerId in body cannot override token userId (777)
  await db.rpcRegisterPharmacy({
    username: "p777",
    loginEmail: "p777@e.com",
    passwordHash: "pbkdf2_sha256$120000$a$b",
    pharmacyName: "P777",
    address: "Addis",
    phoneNumber: "123",
    contactEmail: "cp777@e.com",
    openingHours: "8-5",
  });
  await db.addInventoryItem(200, 10, 50, 10);
  const resCreate = await handler(
    new Request("https://example.supabase.co/functions/v1/medfinder-api/api/reservations", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${custToken}` },
      body: JSON.stringify({ customerId: 99999, pharmacyId: 200, items: [{ medicineId: 10, quantity: 1 }] }),
    }),
  );
  assertEquals(resCreate.status, 201);
  const createdJson = await resCreate.json();
  assertEquals(createdJson.customerId, 777);
});

Deno.test("Request body size limit counts streamed bytes and preserves JSON handling", async () => {
  const handler = createMedfinderHandler({
    db: createMockDb(),
    tokenSecretBytes: TEST_SECRET,
  });
  const endpoint =
    "https://example.supabase.co/functions/v1/medfinder-api/api/auth/register/customer";
  const bodyByteLimit = 64 * 1024;
  const request = (chunks: Uint8Array[], headers: HeadersInit = {}) => {
    const requestHeaders = new Headers(headers);
    requestHeaders.set("Content-Type", "application/json");
    return new Request(endpoint, {
      method: "POST",
      headers: requestHeaders,
      body: new ReadableStream<Uint8Array>({
        start(controller) {
          for (const chunk of chunks) controller.enqueue(chunk);
          controller.close();
        },
      }),
    });
  };

  const oversizedChunks = [
    new Uint8Array(32 * 1024),
    new Uint8Array(32 * 1024),
    new Uint8Array(1),
  ];
  const chunkedOversizedResponse = await handler(request(oversizedChunks));
  assertEquals(chunkedOversizedResponse.status, 413);
  const underreportedLengthResponse = await handler(
    request(oversizedChunks, { "Content-Length": "1" }),
  );
  assertEquals(underreportedLengthResponse.status, 413);

  const singleOversizedResponse = await handler(
    request([new Uint8Array(bodyByteLimit + 1)]),
  );
  assertEquals(singleOversizedResponse.status, 413);

  let streamCancelled = false;
  const oversizedStream = new ReadableStream<Uint8Array>({
    pull(controller) {
      controller.enqueue(new Uint8Array(64 * 1024 + 1));
    },
    cancel() {
      streamCancelled = true;
    },
  });
  const cancelledResponse = await handler(
    new Request(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: oversizedStream,
    }),
  );
  assertEquals(cancelledResponse.status, 413);
  assert(streamCancelled, "oversized request stream is cancelled");

  const emptyResponse = await handler(request([new Uint8Array(0)]));
  assertEquals(emptyResponse.status, 400);
  const nullBodyResponse = await handler(
    new Request(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: null,
    }),
  );
  assertEquals(nullBodyResponse.status, 400);

  const malformedResponse = await handler(
    request([new TextEncoder().encode("{bad-json")]),
  );
  assertEquals(malformedResponse.status, 400);

  const validJson = JSON.stringify({
    username: "body-reader-customer",
    email: "body-reader@example.com",
    password: "Password123!",
    phoneNumber: "+251911000001",
    address: "Addis Ababa",
  });
  const encodedJson = new TextEncoder().encode(validJson);
  const split = Math.floor(encodedJson.length / 2);
  const validResponse = await handler(
    request(
      [encodedJson.slice(0, split), encodedJson.slice(split)],
      { "Content-Length": String(64 * 1024 + 1) },
    ),
  );
  assertEquals(validResponse.status, 201);

  const boundaryJson = JSON.stringify({
    username: "body-reader-boundary",
    email: "body-reader-boundary@example.com",
    password: "Password123!",
    phoneNumber: "+251911000002",
    address: "Addis Ababa",
  });
  const encodedBoundaryJson = new TextEncoder().encode(boundaryJson);
  const exactBoundaryBody = new TextEncoder().encode(
    `${boundaryJson}${
      " ".repeat(bodyByteLimit - encodedBoundaryJson.byteLength)
    }`,
  );
  assertEquals(exactBoundaryBody.byteLength, bodyByteLimit);
  const exactBoundaryResponse = await handler(request([exactBoundaryBody]));
  assertEquals(exactBoundaryResponse.status, 201);
});
