import {
  AuthContext,
  extractBearerToken,
  generateToken,
  hashPassword,
  verifyPassword,
  verifyToken,
} from "./auth.ts";
import { DbClient, MedicineSearchResultDto, NearbyRpcRow } from "./db.ts";
import { ApiError, buildErrorResponse, PgError } from "./errors.ts";

const MAX_BODY_BYTES = 64 * 1024;
const DEFAULT_TTL_SECONDS = 3600;
const MAX_USERNAME_LENGTH = 50;
const MAX_EMAIL_LENGTH = 254;
const MIN_PASSWORD_LENGTH = 8;
const MAX_PASSWORD_LENGTH = 128;
const MAX_PHONE_LENGTH = 20;
const MAX_ADDRESS_LENGTH = 255;
const MAX_PHARMACY_NAME_LENGTH = 120;
const MAX_OPENING_HOURS_LENGTH = 100;
const MAX_SEARCH_LENGTH = 100;
const MAX_MEDICINE_NAME_LENGTH = 150;
const MAX_DESCRIPTION_LENGTH = 1000;
const MAX_CATEGORY_LENGTH = 100;
const MAX_MANUFACTURER_LENGTH = 150;
const MAX_RESERVATION_ITEMS = 50;
const MAX_PRICE = 99_999_999.99;
const MAX_INT32 = 2_147_483_647;
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export interface RouterDeps {
  db: DbClient;
  tokenSecretBytes: Uint8Array;
  tokenTtlSeconds?: number;
  allowedOrigins?: string;
}

function buildStandardHeaders(req: Request, allowedOrigins: string): Headers {
  const headers = new Headers({
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Cache-Control": "no-store",
    "Access-Control-Allow-Methods": "GET, POST, PATCH, DELETE, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
  });

  const rawOrigins = allowedOrigins.trim();
  if (!rawOrigins || rawOrigins === "*") {
    headers.set("Access-Control-Allow-Origin", "*");
  } else {
    const allowedSet = new Set(
      rawOrigins.split(",").map((s) => s.trim()).filter((s) => s.length > 0),
    );
    if (allowedSet.has("*")) {
      headers.set("Access-Control-Allow-Origin", "*");
    } else {
      const origin = req.headers.get("Origin")?.trim();
      if (origin && allowedSet.has(origin)) {
        headers.set("Access-Control-Allow-Origin", origin);
        headers.set("Vary", "Origin");
      }
    }
  }
  return headers;
}

function jsonResponse(req: Request, status: number, body: unknown, allowedOrigins: string): Response {
  const headers = buildStandardHeaders(req, allowedOrigins);
  headers.set("Content-Type", "application/json; charset=UTF-8");
  return new Response(JSON.stringify(body), { status, headers });
}

function emptyResponse(req: Request, status: number, allowedOrigins: string): Response {
  const headers = buildStandardHeaders(req, allowedOrigins);
  return new Response(null, { status, headers });
}

function normalizeApiPath(pathname: string): string {
  // Strip Supabase Edge Function prefix (/functions/v1/medfinder-api or /medfinder-api)
  if (pathname.startsWith("/functions/v1/medfinder-api")) {
    const rest = pathname.slice("/functions/v1/medfinder-api".length);
    return rest.length === 0 ? "/" : rest;
  }
  if (pathname.startsWith("/medfinder-api")) {
    const rest = pathname.slice("/medfinder-api".length);
    return rest.length === 0 ? "/" : rest;
  }
  return pathname;
}

async function readJsonBody<T extends Record<string, unknown>>(
  req: Request,
): Promise<T> {
  const reader = req.body?.getReader();
  const buffer = new Uint8Array(MAX_BODY_BYTES);
  let byteLength = 0;

  if (reader) {
    try {
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        if (value.byteLength > MAX_BODY_BYTES - byteLength) {
          try {
            await reader.cancel();
          } catch {
            // Preserve the 413 response when the stream has already errored or closed.
          }
          throw new ApiError(413, "Request body exceeds maximum allowed size.");
        }
        buffer.set(value, byteLength);
        byteLength += value.byteLength;
      }
    } finally {
      reader.releaseLock();
    }
  }

  const text = new TextDecoder().decode(buffer.subarray(0, byteLength));
  if (text.trim().length === 0) {
    throw new ApiError(400, "Request body cannot be empty.");
  }
  let parsed: unknown;
  try {
    parsed = JSON.parse(text);
  } catch {
    throw new ApiError(400, "Malformed JSON request body.");
  }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
    throw new ApiError(400, "Malformed JSON request body.");
  }
  return parsed as T;
}

function requireText(val: unknown, label: string, maxLen: number): string {
  if (typeof val !== "string" || val.trim().length === 0) {
    throw new ApiError(400, `${label} cannot be null or blank.`);
  }
  const trimmed = val.trim();
  if (trimmed.length > maxLen) {
    throw new ApiError(400, `${label} must not exceed ${maxLen} characters.`);
  }
  return trimmed;
}

function optionalText(val: unknown, label: string, maxLen: number): string {
  if (val === undefined || val === null) {
    return "";
  }
  if (typeof val !== "string") {
    throw new ApiError(400, `${label} must be a string.`);
  }
  const trimmed = val.trim();
  if (trimmed.length > maxLen) {
    throw new ApiError(400, `${label} must not exceed ${maxLen} characters.`);
  }
  return trimmed;
}

function requireEmail(val: unknown, label: string): string {
  const trimmed = requireText(val, label, MAX_EMAIL_LENGTH);
  if (!EMAIL_REGEX.test(trimmed)) {
    throw new ApiError(400, `${label} must be a valid email address.`);
  }
  return trimmed;
}

function validatePasswordStrength(val: unknown): string {
  if (typeof val !== "string" || val.trim().length === 0) {
    throw new ApiError(400, "Password cannot be null or blank.");
  }
  if (val.length < MIN_PASSWORD_LENGTH) {
    throw new ApiError(400, `Password must be at least ${MIN_PASSWORD_LENGTH} characters long.`);
  }
  if (val.length > MAX_PASSWORD_LENGTH) {
    throw new ApiError(400, `Password must not exceed ${MAX_PASSWORD_LENGTH} characters.`);
  }
  return val;
}

function requireQueryParam(url: URL, name: string, maxLen: number): string {
  const val = url.searchParams.get(name);
  if (val === null || val.trim().length === 0) {
    throw new ApiError(400, `Missing or blank query parameter: ${name}`);
  }
  const trimmed = val.trim();
  if (trimmed.length > maxLen) {
    throw new ApiError(400, `Query parameter '${name}' must not exceed ${maxLen} characters.`);
  }
  return trimmed;
}

function requireDoubleParam(url: URL, name: string, min: number, max: number): number {
  const raw = url.searchParams.get(name);
  if (raw === null || raw.trim().length === 0) {
    throw new ApiError(400, `Missing or blank query parameter: ${name}`);
  }
  const parsed = Number(raw.trim());
  if (!Number.isFinite(parsed) || parsed < min || parsed > max) {
    throw new ApiError(400, `Query parameter '${name}' must be between ${min} and ${max}.`);
  }
  return parsed;
}

function parseOptionalPositiveDoubleParam(url: URL, name: string): number | null {
  if (!url.searchParams.has(name)) {
    return null;
  }
  const raw = url.searchParams.get(name);
  if (raw === null || raw.trim().length === 0) {
    throw new ApiError(400, `Query parameter '${name}' cannot be blank.`);
  }
  const parsed = Number(raw.trim());
  if (!Number.isFinite(parsed) || parsed <= 0) {
    throw new ApiError(400, `Query parameter '${name}' must be a positive number.`);
  }
  return parsed;
}

function parsePositiveInt(raw: string, label: string): number {
  if (!/^[0-9]+$/.test(raw)) {
    throw new ApiError(400, `Invalid ${label}.`);
  }
  const num = Number(raw);
  if (!Number.isInteger(num) || num <= 0 || num > MAX_INT32) {
    throw new ApiError(400, `Invalid ${label}.`);
  }
  return num;
}

function validatePrice(raw: unknown): number {
  if (typeof raw !== "number" || !Number.isFinite(raw)) {
    throw new ApiError(400, "Price is required.");
  }
  if (raw < 0) {
    throw new ApiError(400, "Price cannot be negative.");
  }
  if (raw > MAX_PRICE) {
    throw new ApiError(400, "Price exceeds the maximum allowed amount.");
  }
  return Math.round(raw * 100) / 100;
}

function validateQuantity(raw: unknown): number {
  if (typeof raw !== "number" || !Number.isInteger(raw)) {
    throw new ApiError(400, "Quantity available is required.");
  }
  if (raw < 0 || raw > MAX_INT32) {
    throw new ApiError(400, "Quantity available cannot be negative.");
  }
  return raw;
}

function mapNearbyRowToDto(row: NearbyRpcRow): MedicineSearchResultDto {
  const qty = Number(row.available_quantity ?? 0);
  return {
    medicineId: row.medicine_id,
    medicineName: row.medicine_name,
    description: row.description ?? "",
    category: row.category ?? "",
    manufacturer: row.manufacturer ?? "",
    pharmacyId: row.pharmacy_id,
    pharmacyName: row.pharmacy_name,
    pharmacyAddress: row.pharmacy_address,
    pharmacyPhone: row.pharmacy_phone,
    price: Math.round(Number(row.price) * 100) / 100,
    availableQuantity: qty,
    available: qty > 0,
    latitude: row.latitude ?? null,
    longitude: row.longitude ?? null,
    distanceKm: row.distance_km ?? null,
    isPrototype: Boolean(row.is_prototype),
    isEstimated: Boolean(row.is_estimated),
  };
}

function mapPgErrorToApiError(err: PgError, context: "register" | "reservation_create" | "reservation_action" | "inventory" | "search"): ApiError {
  switch (err.code) {
    case "22023":
      return new ApiError(400, err.message || "Invalid request parameters.");
    case "23505":
      return new ApiError(409, context === "register" ? "Username or email is already registered." : "Resource already exists.");
    case "42501":
      return new ApiError(403, "Access denied.");
    case "P0002":
      return new ApiError(404, err.message || "Resource not found.");
    case "P0001":
      return new ApiError(409, err.message || "Operation cannot be completed in the current state.");
    default:
      return new ApiError(500, "An unexpected error occurred.");
  }
}

export function createMedfinderHandler(deps: RouterDeps): (req: Request) => Promise<Response> {
  const { db, tokenSecretBytes } = deps;
  const ttlSeconds = deps.tokenTtlSeconds ?? DEFAULT_TTL_SECONDS;
  const allowedOrigins = deps.allowedOrigins ?? "*";

  async function requireAuth(req: Request): Promise<AuthContext> {
    const token = extractBearerToken(req);
    return await verifyToken(token, tokenSecretBytes);
  }

  function requireRole(auth: AuthContext, expected: "CUSTOMER" | "PHARMACY"): void {
    if (auth.role !== expected) {
      throw new ApiError(403, `Access denied for role: ${auth.role}`);
    }
  }

  async function resolveOwnedPharmacy(ownerUserId: number): Promise<number> {
    const pharmacyId = await db.findPharmacyIdByOwnerUserId(ownerUserId);
    if (!pharmacyId) {
      throw new ApiError(403, "No pharmacy profile associated with this account.");
    }
    return pharmacyId;
  }

  return async (req: Request): Promise<Response> => {
    try {
      const method = req.method.toUpperCase();
      if (method === "OPTIONS") {
        return emptyResponse(req, 204, allowedOrigins);
      }

      const url = new URL(req.url);
      const path = normalizeApiPath(url.pathname);

      // 1. Health check
      if (path === "/api/health") {
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        return jsonResponse(
          req,
          200,
          { status: "UP", service: "MedFinder API", timestamp: new Date().toISOString() },
          allowedOrigins,
        );
      }

      // 2. Customer registration (ADAPTER)
      if (path === "/api/auth/register/customer") {
        if (method !== "POST") throw new ApiError(405, "Method not allowed. Use POST.");
        const body = await readJsonBody(req);
        const username = requireText(body.username, "Username", MAX_USERNAME_LENGTH);
        const email = requireEmail(body.email, "Email");
        const password = validatePasswordStrength(body.password);
        const phoneNumber = requireText(body.phoneNumber, "Phone number", MAX_PHONE_LENGTH);
        const address = requireText(body.address, "Address", MAX_ADDRESS_LENGTH);

        const passwordHash = await hashPassword(password);
        try {
          const user = await db.rpcRegisterCustomer({
            username,
            email,
            passwordHash,
            phoneNumber,
            address,
          });
          const token = await generateToken(user.userId, user.role, tokenSecretBytes, ttlSeconds);
          return jsonResponse(req, 201, { token, expiresInSeconds: ttlSeconds, user }, allowedOrigins);
        } catch (err) {
          if (err instanceof PgError) throw mapPgErrorToApiError(err, "register");
          throw err;
        }
      }

      // 3. Pharmacy registration (ADAPTER)
      if (path === "/api/auth/register/pharmacy") {
        if (method !== "POST") throw new ApiError(405, "Method not allowed. Use POST.");
        const body = await readJsonBody(req);
        const username = requireText(body.username, "Username", MAX_USERNAME_LENGTH);
        const loginEmail = requireEmail(body.loginEmail, "Login email");
        const password = validatePasswordStrength(body.password);
        const pharmacyName = requireText(body.pharmacyName, "Pharmacy name", MAX_PHARMACY_NAME_LENGTH);
        const address = requireText(body.address, "Address", MAX_ADDRESS_LENGTH);
        const phoneNumber = requireText(body.phoneNumber, "Phone number", MAX_PHONE_LENGTH);
        const contactEmail = requireEmail(body.contactEmail, "Contact email");
        const openingHours = requireText(body.openingHours, "Opening hours", MAX_OPENING_HOURS_LENGTH);

        const passwordHash = await hashPassword(password);
        try {
          const user = await db.rpcRegisterPharmacy({
            username,
            loginEmail,
            passwordHash,
            pharmacyName,
            address,
            phoneNumber,
            contactEmail,
            openingHours,
          });
          const token = await generateToken(user.userId, user.role, tokenSecretBytes, ttlSeconds);
          return jsonResponse(req, 201, { token, expiresInSeconds: ttlSeconds, user }, allowedOrigins);
        } catch (err) {
          if (err instanceof PgError) throw mapPgErrorToApiError(err, "register");
          throw err;
        }
      }

      // 4. Login
      if (path === "/api/auth/login") {
        if (method !== "POST") throw new ApiError(405, "Method not allowed. Use POST.");
        const body = await readJsonBody(req);
        const rawIdentifier = body.usernameOrEmail;
        const rawPassword = body.password;
        if (typeof rawIdentifier !== "string" || rawIdentifier.trim().length === 0 ||
            typeof rawPassword !== "string" || rawPassword.length === 0) {
          throw new ApiError(400, "Username or email and password are required.");
        }
        const identifier = rawIdentifier.trim();
        if (identifier.length > MAX_EMAIL_LENGTH) {
          throw new ApiError(400, `Username or email must not exceed ${MAX_EMAIL_LENGTH} characters.`);
        }
        if (rawPassword.length > MAX_PASSWORD_LENGTH) {
          throw new ApiError(400, `Password must not exceed ${MAX_PASSWORD_LENGTH} characters.`);
        }

        const user = await db.findUserForLogin(identifier);
        if (!user || user.isPrototype) {
          throw new ApiError(401, "Invalid credentials.");
        }
        const valid = await verifyPassword(rawPassword, user.passwordHash);
        if (!valid) {
          throw new ApiError(401, "Invalid credentials.");
        }
        const role = user.role.trim().toUpperCase();
        if (role !== "CUSTOMER" && role !== "PHARMACY") {
          throw new ApiError(403, "Unsupported account role.");
        }
        const token = await generateToken(user.userId, role, tokenSecretBytes, ttlSeconds);
        return jsonResponse(
          req,
          200,
          {
            token,
            expiresInSeconds: ttlSeconds,
            user: { userId: user.userId, username: user.username, email: user.email, role },
          },
          allowedOrigins,
        );
      }

      // 5-9. Medicine Search Routes
      if (path === "/api/medicines/search") {
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        const name = requireQueryParam(url, "name", MAX_SEARCH_LENGTH);
        return jsonResponse(req, 200, await db.searchMedicinesByName(name), allowedOrigins);
      }

      if (path === "/api/medicines/category") {
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        const category = requireQueryParam(url, "category", MAX_CATEGORY_LENGTH);
        return jsonResponse(req, 200, await db.searchMedicinesByCategory(category), allowedOrigins);
      }

      if (path === "/api/medicines/available") {
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        const name = requireQueryParam(url, "name", MAX_SEARCH_LENGTH);
        return jsonResponse(req, 200, await db.searchAvailableMedicines(name), allowedOrigins);
      }

      if (path === "/api/medicines/compare") {
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        const name = requireQueryParam(url, "name", MAX_SEARCH_LENGTH);
        return jsonResponse(req, 200, await db.compareMedicinePrices(name), allowedOrigins);
      }

      // 9. Nearby search (ADAPTER)
      if (path === "/api/medicines/nearby") {
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        const name = requireQueryParam(url, "name", MAX_SEARCH_LENGTH);
        if (url.searchParams.has("lat") || url.searchParams.has("lon")) {
          const lat = requireDoubleParam(url, "lat", -90.0, 90.0);
          const lon = requireDoubleParam(url, "lon", -180.0, 180.0);
          const radiusKm = parseOptionalPositiveDoubleParam(url, "radiusKm");
          try {
            const rows = await db.rpcSearchNearbyMedicines(name, lat, lon, radiusKm);
            return jsonResponse(req, 200, rows.map(mapNearbyRowToDto), allowedOrigins);
          } catch (err) {
            if (err instanceof PgError) throw mapPgErrorToApiError(err, "search");
            throw err;
          }
        }
        const address = requireQueryParam(url, "address", MAX_ADDRESS_LENGTH);
        return jsonResponse(
          req,
          200,
          await db.searchAvailableByNameAndAddress(name, address),
          allowedOrigins,
        );
      }

      // 10a/10b. Medicine Catalog
      if (path === "/api/medicines/catalog") {
        if (method === "GET") {
          const name = requireQueryParam(url, "name", MAX_SEARCH_LENGTH);
          return jsonResponse(req, 200, await db.searchCatalogByName(name), allowedOrigins);
        }
        if (method === "POST") {
          const auth = await requireAuth(req);
          requireRole(auth, "PHARMACY");
          await resolveOwnedPharmacy(auth.userId);
          const body = await readJsonBody(req);
          const medicineName = requireText(body.medicineName, "Medicine name", MAX_MEDICINE_NAME_LENGTH);
          const description = optionalText(body.description, "Description", MAX_DESCRIPTION_LENGTH);
          const category = optionalText(body.category, "Category", MAX_CATEGORY_LENGTH);
          const manufacturer = optionalText(body.manufacturer, "Manufacturer", MAX_MANUFACTURER_LENGTH);
          const created = await db.createCatalogMedicine({
            medicineName,
            description,
            category,
            manufacturer,
          });
          return jsonResponse(req, 201, created, allowedOrigins);
        }
        throw new ApiError(405, "Method not allowed. Use GET or POST.");
      }

      // 11-17. Reservations
      if (path === "/api/reservations") {
        const auth = await requireAuth(req);
        if (method !== "POST") throw new ApiError(405, "Method not allowed. Use POST.");
        requireRole(auth, "CUSTOMER");

        const body = await readJsonBody(req);
        const pharmacyId = body.pharmacyId;
        if (typeof pharmacyId !== "number" || !Number.isInteger(pharmacyId) || pharmacyId <= 0 || pharmacyId > MAX_INT32) {
          throw new ApiError(400, "Pharmacy ID must be positive.");
        }
        if (!Array.isArray(body.items) || body.items.length === 0) {
          throw new ApiError(400, "Reservation must include at least one item.");
        }
        if (body.items.length > MAX_RESERVATION_ITEMS) {
          throw new ApiError(400, `Reservation cannot contain more than ${MAX_RESERVATION_ITEMS} items.`);
        }

        const totals = new Map<number, number>();
        const cleanItems: Array<{ medicineId: number; quantity: number }> = [];
        for (const rawItem of body.items) {
          if (!rawItem || typeof rawItem !== "object") {
            throw new ApiError(400, "Each item must have positive medicineId and quantity.");
          }
          const item = rawItem as Record<string, unknown>;
          const medId = item.medicineId;
          const qty = item.quantity;
          if (
            typeof medId !== "number" || !Number.isInteger(medId) || medId <= 0 || medId > MAX_INT32 ||
            typeof qty !== "number" || !Number.isInteger(qty) || qty <= 0 || qty > MAX_INT32
          ) {
            throw new ApiError(400, "Each item must have positive medicineId and quantity.");
          }
          const nextTotal = (totals.get(medId) ?? 0) + qty;
          if (nextTotal > MAX_INT32) {
            throw new ApiError(400, "Combined reservation quantity exceeds the allowed limit.");
          }
          totals.set(medId, nextTotal);
          cleanItems.push({ medicineId: medId, quantity: qty });
        }

        const targetPharmacy = await db.getPharmacyReservationTarget(pharmacyId);
        if (!targetPharmacy) {
          throw new ApiError(404, "Pharmacy not found.");
        }
        if (targetPharmacy.isPrototype) {
          throw new ApiError(
            409,
            "This pharmacy is a prototype listing and cannot accept live reservations. Please choose a registered pharmacy.",
          );
        }

        try {
          const created = await db.rpcCreateReservation(auth.userId, pharmacyId, cleanItems);
          return jsonResponse(req, 201, created, allowedOrigins);
        } catch (err) {
          if (err instanceof PgError) throw mapPgErrorToApiError(err, "reservation_create");
          throw err;
        }
      }

      if (path === "/api/reservations/customer") {
        const auth = await requireAuth(req);
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        requireRole(auth, "CUSTOMER");
        return jsonResponse(req, 200, await db.getCustomerReservations(auth.userId), allowedOrigins);
      }

      if (path === "/api/reservations/pharmacy") {
        const auth = await requireAuth(req);
        if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
        requireRole(auth, "PHARMACY");
        const pharmacyId = await resolveOwnedPharmacy(auth.userId);
        const rawStatus = url.searchParams.get("status");
        let statusFilter: string | null = null;
        if (rawStatus !== null && rawStatus.trim().length > 0) {
          const normalized = rawStatus.trim().toUpperCase();
          if (!["PENDING", "APPROVED", "REJECTED", "CANCELLED"].includes(normalized)) {
            throw new ApiError(400, "Invalid reservation status filter.");
          }
          statusFilter = normalized;
        }
        return jsonResponse(
          req,
          200,
          await db.getPharmacyReservations(pharmacyId, statusFilter),
          allowedOrigins,
        );
      }

      if (path.startsWith("/api/reservations/")) {
        const auth = await requireAuth(req);
        const segments = path.slice("/api/reservations/".length).split("/");
        if (segments.length === 1 && segments[0].length > 0) {
          if (method !== "GET") throw new ApiError(405, "Method not allowed. Use GET.");
          const reservationId = parsePositiveInt(segments[0], "reservation ID");
          const reservation = await db.getReservationById(reservationId);
          if (!reservation) {
            throw new ApiError(404, "Reservation not found.");
          }
          if (auth.role === "CUSTOMER") {
            if (reservation.customerId !== auth.userId) {
              throw new ApiError(403, "Access denied.");
            }
          } else if (auth.role === "PHARMACY") {
            const pharmacyId = await resolveOwnedPharmacy(auth.userId);
            if (reservation.pharmacyId !== pharmacyId) {
              throw new ApiError(403, "Access denied.");
            }
          } else {
            throw new ApiError(403, "Access denied.");
          }
          return jsonResponse(req, 200, reservation, allowedOrigins);
        }

        if (segments.length === 2 && segments[0].length > 0) {
          if (method !== "PATCH") throw new ApiError(405, "Method not allowed. Use PATCH.");
          const reservationId = parsePositiveInt(segments[0], "reservation ID");
          const action = segments[1];
          try {
            if (action === "approve") {
              requireRole(auth, "PHARMACY");
              await resolveOwnedPharmacy(auth.userId);
              return jsonResponse(
                req,
                200,
                await db.rpcApproveReservation(reservationId, auth.userId),
                allowedOrigins,
              );
            }
            if (action === "reject") {
              requireRole(auth, "PHARMACY");
              await resolveOwnedPharmacy(auth.userId);
              return jsonResponse(
                req,
                200,
                await db.rpcRejectReservation(reservationId, auth.userId),
                allowedOrigins,
              );
            }
            if (action === "cancel") {
              requireRole(auth, "CUSTOMER");
              return jsonResponse(
                req,
                200,
                await db.rpcCancelReservation(reservationId, auth.userId),
                allowedOrigins,
              );
            }
          } catch (err) {
            if (err instanceof PgError) throw mapPgErrorToApiError(err, "reservation_action");
            throw err;
          }
        }
        throw new ApiError(404, "Endpoint not found.");
      }

      // 18-22. Pharmacy Inventory
      if (path === "/api/pharmacy/inventory" || path.startsWith("/api/pharmacy/inventory/")) {
        const auth = await requireAuth(req);
        requireRole(auth, "PHARMACY");
        const pharmacyId = await resolveOwnedPharmacy(auth.userId);

        if (path === "/api/pharmacy/inventory") {
          if (method === "GET") {
            return jsonResponse(req, 200, await db.listPharmacyInventory(pharmacyId), allowedOrigins);
          }
          if (method === "POST") {
            const body = await readJsonBody(req);
            const medId = body.medicineId;
            if (typeof medId !== "number" || !Number.isInteger(medId) || medId <= 0 || medId > MAX_INT32) {
              throw new ApiError(400, "Medicine ID must be positive.");
            }
            const price = validatePrice(body.price);
            const qty = validateQuantity(body.quantityAvailable);
            if (!(await db.medicineExists(medId))) {
              throw new ApiError(404, `Medicine not found with ID: ${medId}`);
            }
            try {
              const added = await db.addInventoryItem(pharmacyId, medId, price, qty);
              return jsonResponse(req, 201, added, allowedOrigins);
            } catch (err) {
              if (err instanceof PgError) throw mapPgErrorToApiError(err, "inventory");
              throw err;
            }
          }
          throw new ApiError(405, "Method not allowed. Use GET or POST.");
        }

        const segments = path.slice("/api/pharmacy/inventory/".length).split("/");
        if (segments.length === 1 && segments[0].length > 0) {
          if (method !== "DELETE") throw new ApiError(405, "Method not allowed. Use DELETE.");
          const medicineId = parsePositiveInt(segments[0], "medicine ID");
          const removed = await db.removeInventoryItem(pharmacyId, medicineId);
          if (!removed) {
            throw new ApiError(404, "Inventory item not found for this pharmacy.");
          }
          return jsonResponse(req, 200, { deleted: true, pharmacyId, medicineId }, allowedOrigins);
        }

        if (segments.length === 2 && segments[0].length > 0) {
          const medicineId = parsePositiveInt(segments[0], "medicine ID");
          const action = segments[1];
          if (action === "price") {
            if (method !== "PATCH") throw new ApiError(405, "Method not allowed. Use PATCH.");
            const body = await readJsonBody(req);
            const price = validatePrice(body.price);
            const updated = await db.updateInventoryPrice(pharmacyId, medicineId, price);
            if (!updated) {
              throw new ApiError(404, "Inventory item not found for this pharmacy.");
            }
            return jsonResponse(req, 200, updated, allowedOrigins);
          }
          if (action === "stock") {
            if (method !== "PATCH") throw new ApiError(405, "Method not allowed. Use PATCH.");
            const body = await readJsonBody(req);
            const qty = validateQuantity(body.quantityAvailable);
            const updated = await db.updateInventoryStock(pharmacyId, medicineId, qty);
            if (!updated) {
              throw new ApiError(404, "Inventory item not found for this pharmacy.");
            }
            return jsonResponse(req, 200, updated, allowedOrigins);
          }
        }

        throw new ApiError(404, "Endpoint not found.");
      }

      throw new ApiError(404, "Endpoint not found.");
    } catch (err) {
      if (err instanceof ApiError) {
        return jsonResponse(req, err.status, buildErrorResponse(err.status, err.message), allowedOrigins);
      }
      return jsonResponse(
        req,
        500,
        buildErrorResponse(500, "An unexpected error occurred."),
        allowedOrigins,
      );
    }
  };
}
