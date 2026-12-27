import { CreateReservationRequest, ReservationResponse } from '../types/api';
import { apiRequest } from './apiClient';

export const reservationService = {
  createReservation(
    token: string,
    payload: CreateReservationRequest
  ): Promise<ReservationResponse> {
    return apiRequest<ReservationResponse>('/api/reservations', {
      method: 'POST',
      token,
      body: payload,
    });
  },

  getCustomerReservations(token: string): Promise<ReservationResponse[]> {
    return apiRequest<ReservationResponse[]>('/api/reservations/customer', {
      method: 'GET',
      token,
    });
  },

  cancelReservation(
    token: string,
    reservationId: number
  ): Promise<ReservationResponse> {
    return apiRequest<ReservationResponse>(
      `/api/reservations/${reservationId}/cancel`,
      {
        method: 'PATCH',
        token,
      }
    );
  },
};
