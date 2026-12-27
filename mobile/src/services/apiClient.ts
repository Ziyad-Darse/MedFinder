import { ApiErrorResponse } from '../types/api';
import { API_BASE_URL } from './apiConfig';

const REQUEST_TIMEOUT_MS = 60_000;

export class ApiClientError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
  }
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
  body?: unknown;
  token?: string | null;
}

export async function apiRequest<T>(
  path: string,
  options: RequestOptions = {}
): Promise<T> {
  const { method = 'GET', body, token } = options;
  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);

  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  try {
    const response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });

    const rawText = await response.text();
    let parsed: unknown = null;
    if (rawText) {
      try {
        parsed = JSON.parse(rawText);
      } catch {
        parsed = null;
      }
    }

    if (!response.ok) {
      const apiErr = parsed as Partial<ApiErrorResponse> | null;
      const message =
        apiErr?.message && apiErr.message.trim().length > 0
          ? apiErr.message
          : fallbackErrorMessage(response.status);
      throw new ApiClientError(response.status, message);
    }

    return parsed as T;
  } catch (error) {
    if (error instanceof ApiClientError) {
      throw error;
    }
    if (error instanceof Error && error.name === 'AbortError') {
      throw new ApiClientError(
        0,
        'Request timed out. The server may still be waking up—please check your connection and try again.'
      );
    }
    throw new ApiClientError(
      0,
      'Unable to reach the MedFinder server. Please check that the backend is running.'
    );
  } finally {
    clearTimeout(timeoutId);
  }
}

function fallbackErrorMessage(status: number): string {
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
