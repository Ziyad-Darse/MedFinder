import { ReservationResponse, ReservationStatus } from '../types/api';
import { apiRequest } from './apiClient';

export const pharmacyReservationService = {
  listReservations(
    token: string,
    status?: ReservationStatus
  ): Promise<ReservationResponse[]> {
    const query = status ? `?status=${encodeURIComponent(status)}` : '';
    return apiRequest<ReservationResponse[]>(
      `/api/reservations/pharmacy${query}`,
      {
        method: 'GET',
        token,
      }
    );
  },

  getReservationById(
    token: string,
    reservationId: number
  ): Promise<ReservationResponse> {
    return apiRequest<ReservationResponse>(
      `/api/reservations/${reservationId}`,
      {
        method: 'GET',
        token,
      }
    );
  },

  approveReservation(
    token: string,
    reservationId: number
  ): Promise<ReservationResponse> {
    return apiRequest<ReservationResponse>(
      `/api/reservations/${reservationId}/approve`,
      {
        method: 'PATCH',
        token,
      }
    );
  },

  rejectReservation(
    token: string,
    reservationId: number
  ): Promise<ReservationResponse> {
    return apiRequest<ReservationResponse>(
      `/api/reservations/${reservationId}/reject`,
      {
        method: 'PATCH',
        token,
      }
    );
  },
};
