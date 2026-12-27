import { ApiErrorResponse } from '../types/api';

export const OFFLINE_ERROR_MESSAGE =
  'Unable to reach the MedFinder server. Please check that the backend is running.';

export const TIMEOUT_ERROR_MESSAGE =
  'Request timed out. The server may still be waking up—please check your connection and try again.';

export function fallbackErrorMessage(status: number): string {
  switch (status) {
    case 400:
      return 'Please check your input and try again.';
    case 401:
      return 'Invalid credentials or expired session.';
    case 403:
      return 'You do not have permission to perform this action.';
    case 409:
      return 'An account with those details already exists.';
    case 429:
      return 'Too many attempts. Please wait a few minutes and try again.';
    case 503:
      return 'Server is busy right now. Please try again shortly.';
    default:
      return 'Something went wrong. Please try again.';
  }
}

export function resolveApiErrorMessage(
  status: number,
  payload: unknown
): string {
  if (payload && typeof payload === 'object') {
    const apiErr = payload as Partial<ApiErrorResponse>;
    if (typeof apiErr.message === 'string' && apiErr.message.trim().length > 0) {
      return apiErr.message.trim();
    }
  }
  return fallbackErrorMessage(status);
}

export function mapNetworkErrorMessage(error: unknown): string {
  if (error instanceof Error && error.name === 'AbortError') {
    return TIMEOUT_ERROR_MESSAGE;
  }
  return OFFLINE_ERROR_MESSAGE;
}

export function isOfflineErrorMessage(message: string | null): boolean {
  if (!message) {
    return false;
  }
  const normalized = message.trim();
  return (
    normalized === OFFLINE_ERROR_MESSAGE ||
    normalized === TIMEOUT_ERROR_MESSAGE ||
    /unable to reach the medfinder server|request timed out|check your connection/i.test(
      normalized
    )
  );
}
