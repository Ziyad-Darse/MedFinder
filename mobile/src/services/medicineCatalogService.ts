import { CreateMedicineRequest, MedicineDto } from '../types/api';
import { apiRequest } from './apiClient';

export const medicineCatalogService = {
  searchCatalog(name: string): Promise<MedicineDto[]> {
    const q = encodeURIComponent(name.trim());
    return apiRequest<MedicineDto[]>(`/api/medicines/catalog?name=${q}`);
  },

  createCatalogMedicine(
    token: string,
    payload: CreateMedicineRequest
  ): Promise<MedicineDto> {
    return apiRequest<MedicineDto>('/api/medicines/catalog', {
      method: 'POST',
      token,
      body: payload,
    });
  },
};
