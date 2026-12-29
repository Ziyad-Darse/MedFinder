import { PgError } from "./errors.ts";

export interface UserRecord {
  userId: number;
  username: string;
  email: string;
  passwordHash: string;
  role: string;
  isPrototype: boolean;
}

export interface UserDto {
  userId: number;
  username: string;
  email: string;
  role: string;
}

export interface MedicineDto {
  medicineId: number;
  medicineName: string;
  description: string;
  category: string;
  manufacturer: string;
}

export interface InventoryItemDto {
  pharmacyId: number;
  medicineId: number;
  medicineName: string;
  description: string;
  category: string;
  manufacturer: string;
  price: number;
  quantityAvailable: number;
  available: boolean;
}

export interface MedicineSearchResultDto {
  medicineId: number;
  medicineName: string;
  description: string;
  category: string;
  manufacturer: string;
  pharmacyId: number;
  pharmacyName: string;
  pharmacyAddress: string;
  pharmacyPhone: string;
  price: number;
  availableQuantity: number;
  available: boolean;
  latitude: number | null;
  longitude: number | null;
  distanceKm: number | null;
  isPrototype: boolean;
  isEstimated: boolean;
}

export interface ReservationItemResponseDto {
  itemId: number;
  medicineId: number;
  medicineName?: string;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
}

export interface ReservationResponseDto {
  reservationId: number;
  customerId: number;
  customerName?: string;
  pharmacyId: number;
  pharmacyName?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
  items: ReservationItemResponseDto[];
}

export interface NearbyRpcRow {
  medicine_id: number;
  medicine_name: string;
  description: string | null;
  category: string | null;
  manufacturer: string | null;
  pharmacy_id: number;
  pharmacy_name: string;
  pharmacy_address: string;
  pharmacy_phone: string;
  price: number;
  available_quantity: number;
  latitude: number | null;
  longitude: number | null;
  distance_km: number | null;
  is_prototype: boolean;
  is_estimated: boolean;
}

export interface DbClient {
  // Auth & RPCs
  rpcRegisterCustomer(params: {
    username: string;
    email: string;
    passwordHash: string;
    phoneNumber: string;
    address: string;
  }): Promise<UserDto>;
  rpcRegisterPharmacy(params: {
    username: string;
    loginEmail: string;
    passwordHash: string;
    pharmacyName: string;
    address: string;
    phoneNumber: string;
    contactEmail: string;
    openingHours: string;
  }): Promise<UserDto>;
  findUserForLogin(identifier: string): Promise<UserRecord | null>;

  // Search & Catalog
  searchMedicinesByName(name: string): Promise<MedicineSearchResultDto[]>;
  searchMedicinesByCategory(category: string): Promise<MedicineSearchResultDto[]>;
  searchAvailableMedicines(name: string): Promise<MedicineSearchResultDto[]>;
  compareMedicinePrices(name: string): Promise<MedicineSearchResultDto[]>;
  searchAvailableByNameAndAddress(name: string, address: string): Promise<MedicineSearchResultDto[]>;
  rpcSearchNearbyMedicines(
    name: string,
    latitude: number,
    longitude: number,
    radiusKm: number | null,
  ): Promise<NearbyRpcRow[]>;
  searchCatalogByName(name: string): Promise<MedicineDto[]>;
  createCatalogMedicine(params: {
    medicineName: string;
    description: string;
    category: string;
    manufacturer: string;
  }): Promise<MedicineDto>;

  // Pharmacy ownership & inventory
  findPharmacyIdByOwnerUserId(ownerUserId: number): Promise<number | null>;
  listPharmacyInventory(pharmacyId: number): Promise<InventoryItemDto[]>;
  medicineExists(medicineId: number): Promise<boolean>;
  addInventoryItem(
    pharmacyId: number,
    medicineId: number,
    price: number,
    quantityAvailable: number,
  ): Promise<InventoryItemDto>;
  updateInventoryPrice(
    pharmacyId: number,
    medicineId: number,
    price: number,
  ): Promise<InventoryItemDto | null>;
  updateInventoryStock(
    pharmacyId: number,
    medicineId: number,
    quantityAvailable: number,
  ): Promise<InventoryItemDto | null>;
  removeInventoryItem(pharmacyId: number, medicineId: number): Promise<boolean>;

  // Reservations
  getPharmacyReservationTarget(
    pharmacyId: number,
  ): Promise<{ pharmacyId: number; isPrototype: boolean } | null>;
  rpcCreateReservation(
    customerId: number,
    pharmacyId: number,
    items: Array<{ medicineId: number; quantity: number }>,
  ): Promise<ReservationResponseDto>;
  getCustomerReservations(customerId: number): Promise<ReservationResponseDto[]>;
  getPharmacyReservations(
    pharmacyId: number,
    statusFilter: string | null,
  ): Promise<ReservationResponseDto[]>;
  getReservationById(reservationId: number): Promise<ReservationResponseDto | null>;
  rpcApproveReservation(reservationId: number, ownerUserId: number): Promise<ReservationResponseDto>;
  rpcRejectReservation(reservationId: number, ownerUserId: number): Promise<ReservationResponseDto>;
  rpcCancelReservation(reservationId: number, customerId: number): Promise<ReservationResponseDto>;
}

function escapePostgrestLike(raw: string): string {
  return raw.replace(/\\/g, "\\\\").replace(/%/g, "\\%").replace(/_/g, "\\_").replace(/\*/g, "\\*");
}

function escapePostgresRegexLiteral(raw: string): string {
  return raw.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

function quotePostgrestFilterValue(val: string): string {
  const escaped = val.replace(/\\/g, "\\\\").replace(/"/g, '\\"');
  return `"${escaped}"`;
}

function round2(n: number): number {
  return Math.round(Number(n) * 100) / 100;
}

interface RawInventoryJoinedRow {
  pharmacy_id: number;
  medicine_id: number;
  price: number;
  quantity_available: number;
  is_estimated: boolean;
  medicines: {
    medicine_id: number;
    medicine_name: string;
    description: string | null;
    category: string | null;
    manufacturer: string | null;
  };
  pharmacies: {
    pharmacy_id: number;
    pharmacy_name: string;
    address: string;
    phone_number: string;
    latitude: number | null;
    longitude: number | null;
    is_prototype: boolean;
  };
}

function mapJoinedToSearchResult(row: RawInventoryJoinedRow): MedicineSearchResultDto {
  const qty = Number(row.quantity_available ?? 0);
  return {
    medicineId: row.medicines.medicine_id,
    medicineName: row.medicines.medicine_name,
    description: row.medicines.description ?? "",
    category: row.medicines.category ?? "",
    manufacturer: row.medicines.manufacturer ?? "",
    pharmacyId: row.pharmacies.pharmacy_id,
    pharmacyName: row.pharmacies.pharmacy_name,
    pharmacyAddress: row.pharmacies.address,
    pharmacyPhone: row.pharmacies.phone_number,
    price: round2(row.price),
    availableQuantity: qty,
    available: qty > 0,
    latitude: row.pharmacies.latitude ?? null,
    longitude: row.pharmacies.longitude ?? null,
    distanceKm: null,
    isPrototype: Boolean(row.pharmacies.is_prototype),
    isEstimated: Boolean(row.is_estimated),
  };
}

function mapJoinedToInventoryItem(row: RawInventoryJoinedRow): InventoryItemDto {
  const qty = Number(row.quantity_available ?? 0);
  return {
    pharmacyId: row.pharmacy_id,
    medicineId: row.medicine_id,
    medicineName: row.medicines.medicine_name,
    description: row.medicines.description ?? "",
    category: row.medicines.category ?? "",
    manufacturer: row.medicines.manufacturer ?? "",
    price: round2(row.price),
    quantityAvailable: qty,
    available: qty > 0,
  };
}

interface RawReservationRow {
  reservation_id: number;
  customer_id: number;
  pharmacy_id: number;
  status: string;
  created_at: string;
  updated_at: string;
  pharmacies?: { pharmacy_name?: string | null } | Array<{ pharmacy_name?: string | null }> | null;
  customer_profiles?:
    | { users?: { username?: string | null } | Array<{ username?: string | null }> | null }
    | Array<{ users?: { username?: string | null } | Array<{ username?: string | null }> | null }>
    | null;
  reservation_items?: Array<{
    item_id: number;
    medicine_id: number;
    quantity: number;
    unit_price: number;
    medicines?: { medicine_name?: string | null } | Array<{ medicine_name?: string | null }> | null;
  }>;
}

function pickJoinedOne<T>(val: T | T[] | null | undefined): T | null {
  if (!val) return null;
  return Array.isArray(val) ? (val[0] ?? null) : val;
}

function trimNonEmpty(val: unknown): string | undefined {
  if (typeof val !== "string") return undefined;
  const t = val.trim();
  return t.length > 0 ? t : undefined;
}

function mapRawReservation(row: RawReservationRow): ReservationResponseDto {
  const pharmacyJoin = pickJoinedOne(row.pharmacies);
  const customerProfileJoin = pickJoinedOne(row.customer_profiles);
  const customerUserJoin = pickJoinedOne(customerProfileJoin?.users);
  const pharmacyName = trimNonEmpty(pharmacyJoin?.pharmacy_name);
  const customerName = trimNonEmpty(customerUserJoin?.username);

  const items = (row.reservation_items ?? [])
    .slice()
    .sort((a, b) => a.item_id - b.item_id)
    .map((item) => {
      const medJoin = pickJoinedOne(item.medicines);
      const medicineName = trimNonEmpty(medJoin?.medicine_name);
      const unitPrice = round2(item.unit_price);
      const mapped: ReservationItemResponseDto = {
        itemId: item.item_id,
        medicineId: item.medicine_id,
        quantity: item.quantity,
        unitPrice,
        totalPrice: round2(unitPrice * item.quantity),
      };
      if (medicineName) {
        mapped.medicineName = medicineName;
      }
      return mapped;
    });
  const result: ReservationResponseDto = {
    reservationId: row.reservation_id,
    customerId: row.customer_id,
    pharmacyId: row.pharmacy_id,
    status: row.status,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    items,
  };
  if (customerName) {
    result.customerName = customerName;
  }
  if (pharmacyName) {
    result.pharmacyName = pharmacyName;
  }
  return result;
}

export function createPostgrestDbClient(supabaseUrl: string, serviceRoleKey: string): DbClient {
  const baseUrl = supabaseUrl.replace(/\/+$/, "");

  async function request<T>(
    path: string,
    init: { method?: string; body?: unknown; prefer?: string } = {},
  ): Promise<T> {
    const headers: Record<string, string> = {
      apikey: serviceRoleKey,
      Authorization: `Bearer ${serviceRoleKey}`,
      Accept: "application/json",
    };
    if (init.body !== undefined) {
      headers["Content-Type"] = "application/json";
    }
    if (init.prefer) {
      headers["Prefer"] = init.prefer;
    }

    const res = await fetch(`${baseUrl}/rest/v1${path}`, {
      method: init.method ?? "GET",
      headers,
      body: init.body !== undefined ? JSON.stringify(init.body) : undefined,
    });

    const text = await res.text();
    let parsed: unknown = null;
    if (text) {
      try {
        parsed = JSON.parse(text);
      } catch {
        parsed = text;
      }
    }

    if (!res.ok) {
      const errObj = (parsed && typeof parsed === "object" ? parsed : {}) as {
        code?: string;
        message?: string;
      };
      throw new PgError(errObj.code ?? `HTTP_${res.status}`, errObj.message ?? "Database error.");
    }

    return parsed as T;
  }

  async function callRpc<T>(fnName: string, args: Record<string, unknown>): Promise<T> {
    return await request<T>(`/rpc/${fnName}`, {
      method: "POST",
      body: args,
    });
  }

  const INVENTORY_SEARCH_SELECT =
    "pharmacy_id,medicine_id,price,quantity_available,is_estimated," +
    "medicines!inner(medicine_id,medicine_name,description,category,manufacturer)," +
    "pharmacies!inner(pharmacy_id,pharmacy_name,address,phone_number,latitude,longitude,is_prototype)";

  const INVENTORY_ITEM_SELECT =
    "pharmacy_id,medicine_id,price,quantity_available,is_estimated," +
    "medicines!inner(medicine_id,medicine_name,description,category,manufacturer)";

  const RESERVATION_SELECT =
    "reservation_id,customer_id,pharmacy_id,status,created_at,updated_at," +
    "pharmacies!reservations_pharmacy_id_fkey(pharmacy_name)," +
    "customer_profiles!reservations_customer_id_fkey(users!fk_customer_profiles_user_role(username))," +
    "reservation_items(item_id,medicine_id,quantity,unit_price,medicines!reservation_items_medicine_id_fkey(medicine_name))";

  return {
    async rpcRegisterCustomer(params) {
      const rows = await callRpc<Array<{
        user_id: number;
        username: string;
        email: string;
        role: string;
      }>>("rpc_register_customer", {
        p_username: params.username,
        p_email: params.email,
        p_password_hash: params.passwordHash,
        p_phone_number: params.phoneNumber,
        p_address: params.address,
      });
      const row = rows[0];
      return {
        userId: row.user_id,
        username: row.username,
        email: row.email,
        role: row.role,
      };
    },

    async rpcRegisterPharmacy(params) {
      const rows = await callRpc<Array<{
        user_id: number;
        username: string;
        email: string;
        role: string;
      }>>("rpc_register_pharmacy", {
        p_username: params.username,
        p_login_email: params.loginEmail,
        p_password_hash: params.passwordHash,
        p_pharmacy_name: params.pharmacyName,
        p_address: params.address,
        p_phone_number: params.phoneNumber,
        p_contact_email: params.contactEmail,
        p_opening_hours: params.openingHours,
      });
      const row = rows[0];
      return {
        userId: row.user_id,
        username: row.username,
        email: row.email,
        role: row.role,
      };
    },

    async findUserForLogin(identifier: string) {
      const qVal = quotePostgrestFilterValue(escapePostgrestLike(identifier.trim()));
      const orFilter = encodeURIComponent(`(username.ilike.${qVal},email.ilike.${qVal})`);
      const rows = await request<Array<{
        user_id: number;
        username: string;
        email: string;
        password_hash: string;
        role: string;
        is_prototype: boolean;
      }>>(
        `/users?select=user_id,username,email,password_hash,role,is_prototype&or=${orFilter}&limit=1`,
      );
      if (!rows || rows.length === 0) return null;
      const u = rows[0];
      return {
        userId: u.user_id,
        username: u.username,
        email: u.email,
        passwordHash: u.password_hash,
        role: u.role,
        isPrototype: Boolean(u.is_prototype),
      };
    },

    async searchMedicinesByName(name: string) {
      const pattern = encodeURIComponent(
        escapePostgresRegexLiteral(name.trim()),
      );
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_SEARCH_SELECT}&medicines.medicine_name=imatch.${pattern}&order=price.asc`,
      );
      return rows.map(mapJoinedToSearchResult);
    },

    async searchMedicinesByCategory(category: string) {
      const exact = encodeURIComponent(escapePostgrestLike(category.trim()));
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_SEARCH_SELECT}&medicines.category=ilike.${exact}&order=price.asc`,
      );
      return rows.map(mapJoinedToSearchResult);
    },

    async searchAvailableMedicines(name: string) {
      const pattern = encodeURIComponent(`*${escapePostgrestLike(name.trim())}*`);
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_SEARCH_SELECT}&quantity_available=gt.0&medicines.medicine_name=ilike.${pattern}&order=price.asc`,
      );
      return rows.map(mapJoinedToSearchResult);
    },

    async compareMedicinePrices(name: string) {
      const exact = encodeURIComponent(escapePostgrestLike(name.trim()));
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_SEARCH_SELECT}&quantity_available=gt.0&medicines.medicine_name=ilike.${exact}&order=price.asc`,
      );
      return rows.map(mapJoinedToSearchResult);
    },

    async searchAvailableByNameAndAddress(name: string, address: string) {
      const namePattern = encodeURIComponent(`*${escapePostgrestLike(name.trim())}*`);
      const addrPattern = encodeURIComponent(`*${escapePostgrestLike(address.trim())}*`);
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_SEARCH_SELECT}&quantity_available=gt.0&medicines.medicine_name=ilike.${namePattern}&pharmacies.address=ilike.${addrPattern}&order=price.asc`,
      );
      return rows.map(mapJoinedToSearchResult);
    },

    async rpcSearchNearbyMedicines(name, latitude, longitude, radiusKm) {
      return await callRpc<NearbyRpcRow[]>("rpc_search_nearby_medicines", {
        p_medicine_name: name,
        p_latitude: latitude,
        p_longitude: longitude,
        p_radius_km: radiusKm,
      });
    },

    async searchCatalogByName(name: string) {
      const pattern = encodeURIComponent(`*${escapePostgrestLike(name.trim())}*`);
      const rows = await request<Array<{
        medicine_id: number;
        medicine_name: string;
        description: string | null;
        category: string | null;
        manufacturer: string | null;
      }>>(
        `/medicines?select=medicine_id,medicine_name,description,category,manufacturer&medicine_name=ilike.${pattern}&order=medicine_name.asc`,
      );
      return rows.map((m) => ({
        medicineId: m.medicine_id,
        medicineName: m.medicine_name,
        description: m.description ?? "",
        category: m.category ?? "",
        manufacturer: m.manufacturer ?? "",
      }));
    },

    async createCatalogMedicine(params) {
      const rows = await request<Array<{
        medicine_id: number;
        medicine_name: string;
        description: string | null;
        category: string | null;
        manufacturer: string | null;
      }>>("/medicines?select=medicine_id,medicine_name,description,category,manufacturer", {
        method: "POST",
        prefer: "return=representation",
        body: {
          medicine_name: params.medicineName,
          description: params.description,
          category: params.category,
          manufacturer: params.manufacturer,
        },
      });
      const m = rows[0];
      return {
        medicineId: m.medicine_id,
        medicineName: m.medicine_name,
        description: m.description ?? "",
        category: m.category ?? "",
        manufacturer: m.manufacturer ?? "",
      };
    },

    async findPharmacyIdByOwnerUserId(ownerUserId: number) {
      const rows = await request<Array<{ pharmacy_id: number }>>(
        `/pharmacies?select=pharmacy_id&user_id=eq.${ownerUserId}&limit=1`,
      );
      return rows.length > 0 ? rows[0].pharmacy_id : null;
    },

    async listPharmacyInventory(pharmacyId: number) {
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_ITEM_SELECT}&pharmacy_id=eq.${pharmacyId}`,
      );
      return rows
        .map(mapJoinedToInventoryItem)
        .sort((a, b) => a.medicineName.localeCompare(b.medicineName));
    },

    async medicineExists(medicineId: number) {
      const rows = await request<Array<{ medicine_id: number }>>(
        `/medicines?select=medicine_id&medicine_id=eq.${medicineId}&limit=1`,
      );
      return rows.length > 0;
    },

    async addInventoryItem(pharmacyId, medicineId, price, quantityAvailable) {
      await request<unknown>("/inventory", {
        method: "POST",
        prefer: "return=minimal",
        body: {
          pharmacy_id: pharmacyId,
          medicine_id: medicineId,
          price: round2(price),
          quantity_available: quantityAvailable,
          updated_at: new Date().toISOString(),
        },
      });
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_ITEM_SELECT}&pharmacy_id=eq.${pharmacyId}&medicine_id=eq.${medicineId}&limit=1`,
      );
      return mapJoinedToInventoryItem(rows[0]);
    },

    async updateInventoryPrice(pharmacyId, medicineId, price) {
      const updated = await request<Array<{ medicine_id: number }>>(
        `/inventory?pharmacy_id=eq.${pharmacyId}&medicine_id=eq.${medicineId}&select=medicine_id`,
        {
          method: "PATCH",
          prefer: "return=representation",
          body: { price: round2(price), updated_at: new Date().toISOString() },
        },
      );
      if (updated.length === 0) return null;
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_ITEM_SELECT}&pharmacy_id=eq.${pharmacyId}&medicine_id=eq.${medicineId}&limit=1`,
      );
      return rows.length > 0 ? mapJoinedToInventoryItem(rows[0]) : null;
    },

    async updateInventoryStock(pharmacyId, medicineId, quantityAvailable) {
      const updated = await request<Array<{ medicine_id: number }>>(
        `/inventory?pharmacy_id=eq.${pharmacyId}&medicine_id=eq.${medicineId}&select=medicine_id`,
        {
          method: "PATCH",
          prefer: "return=representation",
          body: { quantity_available: quantityAvailable, updated_at: new Date().toISOString() },
        },
      );
      if (updated.length === 0) return null;
      const rows = await request<RawInventoryJoinedRow[]>(
        `/inventory?select=${INVENTORY_ITEM_SELECT}&pharmacy_id=eq.${pharmacyId}&medicine_id=eq.${medicineId}&limit=1`,
      );
      return rows.length > 0 ? mapJoinedToInventoryItem(rows[0]) : null;
    },

    async removeInventoryItem(pharmacyId, medicineId) {
      const deleted = await request<Array<{ medicine_id: number }>>(
        `/inventory?pharmacy_id=eq.${pharmacyId}&medicine_id=eq.${medicineId}&select=medicine_id`,
        {
          method: "DELETE",
          prefer: "return=representation",
        },
      );
      return deleted.length > 0;
    },

    async getPharmacyReservationTarget(pharmacyId: number) {
      const rows = await request<Array<{ pharmacy_id: number; is_prototype: boolean }>>(
        `/pharmacies?select=pharmacy_id,is_prototype&pharmacy_id=eq.${pharmacyId}&limit=1`,
      );
      if (!rows || rows.length === 0) return null;
      return {
        pharmacyId: rows[0].pharmacy_id,
        isPrototype: Boolean(rows[0].is_prototype),
      };
    },

    async rpcCreateReservation(customerId, pharmacyId, items) {
      return await callRpc<ReservationResponseDto>("rpc_create_reservation", {
        p_customer_id: customerId,
        p_pharmacy_id: pharmacyId,
        p_items: items,
      });
    },

    async getCustomerReservations(customerId: number) {
      const rows = await request<RawReservationRow[]>(
        `/reservations?select=${RESERVATION_SELECT}&customer_id=eq.${customerId}&order=created_at.desc,reservation_id.desc`,
      );
      return rows.map(mapRawReservation);
    },

    async getPharmacyReservations(pharmacyId: number, statusFilter: string | null) {
      const statusClause = statusFilter ? `&status=eq.${encodeURIComponent(statusFilter)}` : "";
      const rows = await request<RawReservationRow[]>(
        `/reservations?select=${RESERVATION_SELECT}&pharmacy_id=eq.${pharmacyId}${statusClause}&order=created_at.desc,reservation_id.desc`,
      );
      return rows.map(mapRawReservation);
    },

    async getReservationById(reservationId: number) {
      const rows = await request<RawReservationRow[]>(
        `/reservations?select=${RESERVATION_SELECT}&reservation_id=eq.${reservationId}&limit=1`,
      );
      return rows.length > 0 ? mapRawReservation(rows[0]) : null;
    },

    async rpcApproveReservation(reservationId, ownerUserId) {
      return await callRpc<ReservationResponseDto>("rpc_approve_reservation", {
        p_reservation_id: reservationId,
        p_owner_user_id: ownerUserId,
      });
    },

    async rpcRejectReservation(reservationId, ownerUserId) {
      return await callRpc<ReservationResponseDto>("rpc_reject_reservation", {
        p_reservation_id: reservationId,
        p_owner_user_id: ownerUserId,
      });
    },

    async rpcCancelReservation(reservationId, customerId) {
      return await callRpc<ReservationResponseDto>("rpc_cancel_reservation", {
        p_reservation_id: reservationId,
        p_customer_id: customerId,
      });
    },
  };
}
