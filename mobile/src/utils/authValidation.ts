export const AUTH_LIMITS = {
  USERNAME_MAX: 50,
  EMAIL_MAX: 254,
  PASSWORD_MIN: 8,
  PASSWORD_MAX: 128,
  PHONE_MAX: 20,
  ADDRESS_MAX: 255,
  PHARMACY_NAME_MAX: 120,
  OPENING_HOURS_MAX: 100,
} as const;

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateRequired(
  value: string,
  label: string,
  maxLength: number
): string | null {
  const trimmed = value.trim();
  if (!trimmed) {
    return `${label} is required.`;
  }
  if (trimmed.length > maxLength) {
    return `${label} must not exceed ${maxLength} characters.`;
  }
  return null;
}

export function validateEmail(value: string, label = 'Email'): string | null {
  const requiredError = validateRequired(value, label, AUTH_LIMITS.EMAIL_MAX);
  if (requiredError) {
    return requiredError;
  }
  if (!EMAIL_REGEX.test(value.trim())) {
    return `Enter a valid ${label.toLowerCase()}.`;
  }
  return null;
}

export function validateLoginPassword(value: string): string | null {
  if (!value) {
    return 'Password is required.';
  }
  if (value.length > AUTH_LIMITS.PASSWORD_MAX) {
    return `Password must not exceed ${AUTH_LIMITS.PASSWORD_MAX} characters.`;
  }
  return null;
}

export function validateRegisterPassword(value: string): string | null {
  if (!value || !value.trim()) {
    return 'Password is required.';
  }
  if (value.length < AUTH_LIMITS.PASSWORD_MIN) {
    return `Password must be at least ${AUTH_LIMITS.PASSWORD_MIN} characters.`;
  }
  if (value.length > AUTH_LIMITS.PASSWORD_MAX) {
    return `Password must not exceed ${AUTH_LIMITS.PASSWORD_MAX} characters.`;
  }
  return null;
}
