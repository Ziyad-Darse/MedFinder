export type UserRole = 'CUSTOMER' | 'PHARMACY';

export interface UserDto {
  userId: number;
  username: string;
  email: string;
  role: UserRole;
}

export interface CustomerRegisterRequest {
  username: string;
  email: string;
  password: string;
  phoneNumber: string;
  address: string;
}

export interface PharmacyRegisterRequest {
  username: string;
  loginEmail: string;
  password: string;
  pharmacyName: string;
  address: string;
  phoneNumber: string;
  contactEmail: string;
  openingHours: string;
}

export interface LoginRequest {
  usernameOrEmail: string;
  password: string;
}

export interface AuthResponse {
  token: string;
  expiresInSeconds: number;
  user: UserDto;
}

export interface ApiErrorResponse {
  status: number;
  error: string;
  message: string;
  timestamp: string;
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
  latitude?: number | null;
  longitude?: number | null;
  distanceKm?: number | null;
  isPrototype?: boolean;
  isEstimated?: boolean;
}

export type ReservationStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface ReservationItemRequest {
  medicineId: number;
  quantity: number;
}

export interface CreateReservationRequest {
  pharmacyId: number;
  items: ReservationItemRequest[];
}

export interface ReservationItemResponse {
  itemId: number;
  medicineId: number;
  medicineName?: string;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
}

export interface ReservationResponse {
  reservationId: number;
  customerId: number;
  customerName?: string;
  pharmacyId: number;
  pharmacyName?: string;
  status: ReservationStatus;
  createdAt: string | null;
  updatedAt: string | null;
  items: ReservationItemResponse[];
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

export interface MedicineDto {
  medicineId: number;
  medicineName: string;
  description: string;
  category: string;
  manufacturer: string;
}

export interface CreateMedicineRequest {
  medicineName: string;
  description?: string;
  category?: string;
  manufacturer?: string;
}

export interface AddInventoryRequest {
  medicineId: number;
  price: number;
  quantityAvailable: number;
}

export interface UpdatePriceRequest {
  price: number;
}

export interface UpdateStockRequest {
  quantityAvailable: number;
}

export interface DeleteInventoryResponse {
  deleted: boolean;
  pharmacyId: number;
  medicineId: number;
}
