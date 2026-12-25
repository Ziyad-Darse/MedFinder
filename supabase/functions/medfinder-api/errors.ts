export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

export class PgError extends Error {
  readonly code: string;

  constructor(code: string, message: string) {
    super(message);
    this.name = "PgError";
    this.code = code;
  }
}

export interface ErrorResponseDto {
  status: number;
  error: string;
  message: string;
  timestamp: string;
}

export function reasonPhrase(status: number): string {
  switch (status) {
    case 400:
      return "Bad Request";
    case 401:
      return "Unauthorized";
    case 403:
      return "Forbidden";
    case 404:
      return "Not Found";
    case 405:
      return "Method Not Allowed";
    case 409:
      return "Conflict";
    case 413:
      return "Payload Too Large";
    case 429:
      return "Too Many Requests";
    case 503:
      return "Service Unavailable";
    default:
      return status >= 500 ? "Internal Server Error" : "Error";
  }
}

export function buildErrorResponse(status: number, message: string): ErrorResponseDto {
  return {
    status,
    error: reasonPhrase(status),
    message: message.trim(),
    timestamp: new Date().toISOString(),
  };
}
