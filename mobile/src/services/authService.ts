import {
  AuthResponse,
  CustomerRegisterRequest,
  LoginRequest,
  PharmacyRegisterRequest,
} from '../types/api';
import { apiRequest } from './apiClient';

export const authService = {
  registerCustomer(payload: CustomerRegisterRequest): Promise<AuthResponse> {
    return apiRequest<AuthResponse>('/api/auth/register/customer', {
      method: 'POST',
      body: payload,
    });
  },

  registerPharmacy(payload: PharmacyRegisterRequest): Promise<AuthResponse> {
    return apiRequest<AuthResponse>('/api/auth/register/pharmacy', {
      method: 'POST',
      body: payload,
    });
  },

  login(payload: LoginRequest): Promise<AuthResponse> {
    return apiRequest<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: payload,
    });
  },
};
