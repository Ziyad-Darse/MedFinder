import { ApiError } from "./errors.ts";

const PBKDF2_PREFIX = "pbkdf2_sha256";
const DEFAULT_ITERATIONS = 120_000;
const SALT_BYTES = 16;
const KEY_LENGTH_BITS = 256;
const DEFAULT_TTL_SECONDS = 3600;
const MAX_CLOCK_SKEW_SECONDS = 30;
const MIN_SECRET_BYTES = 32;

const textEncoder = new TextEncoder();
const textDecoder = new TextDecoder();

export type UserRole = "CUSTOMER" | "PHARMACY";

export interface AuthContext {
  userId: number;
  role: UserRole;
}

function toStandardBase64(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function fromStandardBase64(b64: string): Uint8Array {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

export function toBase64UrlNoPad(bytes: Uint8Array): string {
  return toStandardBase64(bytes)
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

export function fromBase64UrlNoPad(b64url: string): Uint8Array {
  if (!/^[A-Za-z0-9_-]+$/.test(b64url)) {
    throw new Error("Invalid base64url characters.");
  }
  let b64 = b64url.replace(/-/g, "+").replace(/_/g, "/");
  while (b64.length % 4 !== 0) {
    b64 += "=";
  }
  return fromStandardBase64(b64);
}

export function constantTimeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) {
    return false;
  }
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

async function derivePbkdf2Bits(
  password: string,
  salt: Uint8Array,
  iterations: number,
  keyLengthBits: number,
): Promise<Uint8Array> {
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    textEncoder.encode(password),
    "PBKDF2",
    false,
    ["deriveBits"],
  );
  const derivedBuffer = await crypto.subtle.deriveBits(
    {
      name: "PBKDF2",
      hash: "SHA-256",
      salt: salt as BufferSource,
      iterations,
    },
    keyMaterial,
    keyLengthBits,
  );
  return new Uint8Array(derivedBuffer);
}

/**
 * Hashes a plaintext password using PBKDF2WithHmacSHA256 (120,000 iterations, 16-byte salt, 256-bit key).
 * Output format matches Java PasswordUtil: pbkdf2_sha256$iterations$base64Salt$base64Hash
 */
export async function hashPassword(rawPassword: string): Promise<string> {
  if (!rawPassword || rawPassword.trim().length === 0) {
    throw new ApiError(400, "Password cannot be null or blank.");
  }
  const salt = new Uint8Array(SALT_BYTES);
  crypto.getRandomValues(salt);
  const derived = await derivePbkdf2Bits(rawPassword, salt, DEFAULT_ITERATIONS, KEY_LENGTH_BITS);
  return `${PBKDF2_PREFIX}$${DEFAULT_ITERATIONS}$${toStandardBase64(salt)}$${toStandardBase64(derived)}`;
}

/**
 * Verifies a plaintext password against a stored pbkdf2_sha256$... hash in constant time.
 */
export async function verifyPassword(rawPassword: string, storedHash: string): Promise<boolean> {
  if (!rawPassword || !storedHash || storedHash.trim().length === 0) {
    return false;
  }
  const parts = storedHash.split("$");
  if (parts.length !== 4 || parts[0] !== PBKDF2_PREFIX) {
    return false;
  }
  const iterations = Number(parts[1]);
  if (!Number.isInteger(iterations) || iterations <= 0) {
    return false;
  }
  let salt: Uint8Array;
  let expectedHash: Uint8Array;
  try {
    salt = fromStandardBase64(parts[2]);
    expectedHash = fromStandardBase64(parts[3]);
  } catch {
    return false;
  }
  if (salt.length === 0 || expectedHash.length === 0) {
    return false;
  }
  const actualHash = await derivePbkdf2Bits(rawPassword, salt, iterations, expectedHash.length * 8);
  return constantTimeEqual(actualHash, expectedHash);
}

async function signHmacSha256(secretBytes: Uint8Array, data: Uint8Array): Promise<Uint8Array> {
  const key = await crypto.subtle.importKey(
    "raw",
    secretBytes as BufferSource,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("HMAC", key, data as BufferSource);
  return new Uint8Array(sig);
}

export function validateSecretBytes(secretBytes: Uint8Array): void {
  if (!secretBytes || secretBytes.length < MIN_SECRET_BYTES) {
    throw new Error(`API_TOKEN_SECRET must be at least ${MIN_SECRET_BYTES} bytes long.`);
  }
}

export async function generateToken(
  userId: number,
  role: string,
  secretBytes: Uint8Array,
  ttlSeconds: number = DEFAULT_TTL_SECONDS,
  nowEpochSeconds?: number,
): Promise<string> {
  validateSecretBytes(secretBytes);
  if (!Number.isInteger(userId) || userId <= 0) {
    throw new Error("User ID must be positive.");
  }
  const normalizedRole = role.trim().toUpperCase();
  if (normalizedRole !== "CUSTOMER" && normalizedRole !== "PHARMACY") {
    throw new Error(`Unsupported role: ${normalizedRole}`);
  }
  if (ttlSeconds <= 0) {
    throw new Error("Token TTL must be greater than 0 seconds.");
  }

  const issuedAt = nowEpochSeconds ?? Math.floor(Date.now() / 1000);
  const expiresAt = issuedAt + ttlSeconds;
  const payload = `${userId}:${normalizedRole}:${issuedAt}:${expiresAt}`;
  const encodedPayload = toBase64UrlNoPad(textEncoder.encode(payload));
  const sigBytes = await signHmacSha256(secretBytes, textEncoder.encode(encodedPayload));
  const encodedSig = toBase64UrlNoPad(sigBytes);
  return `${encodedPayload}.${encodedSig}`;
}

export async function verifyToken(
  token: string,
  secretBytes: Uint8Array,
  nowEpochSeconds?: number,
): Promise<AuthContext> {
  validateSecretBytes(secretBytes);
  if (!token || token.trim().length === 0) {
    throw new ApiError(401, "Missing authentication token.");
  }

  const trimmed = token.trim();
  const dotIndex = trimmed.indexOf(".");
  if (dotIndex <= 0 || dotIndex !== trimmed.lastIndexOf(".") || dotIndex === trimmed.length - 1) {
    throw new ApiError(401, "Invalid authentication token format.");
  }

  const encodedPayload = trimmed.slice(0, dotIndex);
  const encodedSignature = trimmed.slice(dotIndex + 1);

  let actualSignature: Uint8Array;
  let payloadBytes: Uint8Array;
  try {
    actualSignature = fromBase64UrlNoPad(encodedSignature);
    payloadBytes = fromBase64UrlNoPad(encodedPayload);
  } catch {
    throw new ApiError(401, "Malformed authentication token.");
  }

  const expectedSignature = await signHmacSha256(secretBytes, textEncoder.encode(encodedPayload));
  if (!constantTimeEqual(expectedSignature, actualSignature)) {
    throw new ApiError(401, "Invalid authentication token signature.");
  }

  const payload = textDecoder.decode(payloadBytes);
  const parts = payload.split(":");
  if (parts.length !== 4) {
    throw new ApiError(401, "Malformed authentication token payload.");
  }

  const userId = Number(parts[0]);
  const normalizedRole = parts[1].trim().toUpperCase();
  const issuedAt = Number(parts[2]);
  const expiresAt = Number(parts[3]);

  if (
    !Number.isInteger(userId) ||
    userId <= 0 ||
    (normalizedRole !== "CUSTOMER" && normalizedRole !== "PHARMACY") ||
    !Number.isInteger(issuedAt) ||
    !Number.isInteger(expiresAt) ||
    issuedAt <= 0 ||
    expiresAt <= 0 ||
    expiresAt <= issuedAt
  ) {
    throw new ApiError(401, "Invalid authentication token claims.");
  }

  const now = nowEpochSeconds ?? Math.floor(Date.now() / 1000);
  if (issuedAt > now && issuedAt - now > MAX_CLOCK_SKEW_SECONDS) {
    throw new ApiError(401, "Authentication token issued in the future.");
  }
  if (now >= expiresAt) {
    throw new ApiError(401, "Authentication token has expired.");
  }

  return { userId, role: normalizedRole };
}

export function extractBearerToken(req: Request): string {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader || authHeader.trim().length === 0) {
    throw new ApiError(401, "Missing Authorization header.");
  }
  const trimmed = authHeader.trim();
  if (trimmed.length < 8 || !trimmed.slice(0, 7).toLowerCase().startsWith("bearer ")) {
    throw new ApiError(401, "Authorization header must use Bearer scheme.");
  }
  const token = trimmed.slice(7).trim();
  if (token.length === 0) {
    throw new ApiError(401, "Missing authentication token.");
  }
  return token;
}
