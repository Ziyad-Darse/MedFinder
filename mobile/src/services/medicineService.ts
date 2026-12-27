import { MedicineSearchResultDto } from '../types/api';
import { apiRequest } from './apiClient';

export const medicineService = {
  searchByName(name: string): Promise<MedicineSearchResultDto[]> {
    const q = encodeURIComponent(name.trim());
    return apiRequest<MedicineSearchResultDto[]>(`/api/medicines/search?name=${q}`);
  },

  searchAvailableByName(name: string): Promise<MedicineSearchResultDto[]> {
    const q = encodeURIComponent(name.trim());
    return apiRequest<MedicineSearchResultDto[]>(
      `/api/medicines/available?name=${q}`
    );
  },

  searchByCategory(category: string): Promise<MedicineSearchResultDto[]> {
    const q = encodeURIComponent(category.trim());
    return apiRequest<MedicineSearchResultDto[]>(
      `/api/medicines/category?category=${q}`
    );
  },

  comparePrices(exactMedicineName: string): Promise<MedicineSearchResultDto[]> {
    const q = encodeURIComponent(exactMedicineName.trim());
    return apiRequest<MedicineSearchResultDto[]>(
      `/api/medicines/compare?name=${q}`
    );
  },

  searchNearby(
    name: string,
    address: string
  ): Promise<MedicineSearchResultDto[]> {
    const qName = encodeURIComponent(name.trim());
    const qAddress = encodeURIComponent(address.trim());
    return apiRequest<MedicineSearchResultDto[]>(
      `/api/medicines/nearby?name=${qName}&address=${qAddress}`
    );
  },

  searchNearbyByCoordinates(
    name: string,
    lat: number,
    lon: number,
    radiusKm: number = 10
  ): Promise<MedicineSearchResultDto[]> {
    const qName = encodeURIComponent(name.trim());
    return apiRequest<MedicineSearchResultDto[]>(
      `/api/medicines/nearby?name=${qName}&lat=${encodeURIComponent(String(lat))}&lon=${encodeURIComponent(String(lon))}&radiusKm=${encodeURIComponent(String(radiusKm))}`
    );
  },
};
