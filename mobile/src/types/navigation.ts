import {
  InventoryItemDto,
  MedicineDto,
  MedicineSearchResultDto,
} from './api';

export type AuthStackParamList = {
  Welcome: undefined;
  AccountSelect: undefined;
  CustomerLogin: undefined;
  CustomerRegister: undefined;
  PharmacyLogin: undefined;
  PharmacyRegister: undefined;
};

export type CustomerStackParamList = {
  CustomerDashboard: undefined;
  MedicineSearch: { category?: string } | undefined;
  ReservationForm: { medicine: MedicineSearchResultDto };
  CustomerReservations: undefined;
  CustomerProfile: undefined;
};

export type PharmacyStackParamList = {
  PharmacyDashboard: undefined;
  PharmacyReservations: { initialStatus?: 'PENDING' } | undefined;
  PharmacyReservationDetails: { reservationId: number };
  PharmacyInventory: undefined;
  MedicineCatalog: undefined;
  CreateMedicine: { initialName?: string } | undefined;
  AddInventory: { medicine: MedicineDto };
  EditInventoryPrice: { item: InventoryItemDto };
  EditInventoryStock: { item: InventoryItemDto };
  PharmacyProfile: undefined;
};

// Kept for existing unauthenticated screen imports
export type RootStackParamList = AuthStackParamList;
