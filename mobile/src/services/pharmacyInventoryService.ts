import {
  AddInventoryRequest,
  DeleteInventoryResponse,
  InventoryItemDto,
  UpdatePriceRequest,
  UpdateStockRequest,
} from '../types/api';
import { apiRequest } from './apiClient';

export const pharmacyInventoryService = {
  listInventory(token: string): Promise<InventoryItemDto[]> {
    return apiRequest<InventoryItemDto[]>('/api/pharmacy/inventory', {
      method: 'GET',
      token,
    });
  },

  addInventory(
    token: string,
    payload: AddInventoryRequest
  ): Promise<InventoryItemDto> {
    return apiRequest<InventoryItemDto>('/api/pharmacy/inventory', {
      method: 'POST',
      token,
      body: payload,
    });
  },

  updatePrice(
    token: string,
    medicineId: number,
    payload: UpdatePriceRequest
  ): Promise<InventoryItemDto> {
    return apiRequest<InventoryItemDto>(
      `/api/pharmacy/inventory/${medicineId}/price`,
      {
        method: 'PATCH',
        token,
        body: payload,
      }
    );
  },

  updateStock(
    token: string,
    medicineId: number,
    payload: UpdateStockRequest
  ): Promise<InventoryItemDto> {
    return apiRequest<InventoryItemDto>(
      `/api/pharmacy/inventory/${medicineId}/stock`,
      {
        method: 'PATCH',
        token,
        body: payload,
      }
    );
  },

  removeInventory(
    token: string,
    medicineId: number
  ): Promise<DeleteInventoryResponse> {
    return apiRequest<DeleteInventoryResponse>(
      `/api/pharmacy/inventory/${medicineId}`,
      {
        method: 'DELETE',
        token,
      }
    );
  },
};
