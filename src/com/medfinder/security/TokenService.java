package com.medfinder.security;

import com.medfinder.exception.ApiException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class TokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;
    private static final long DEFAULT_TTL_SECONDS = 3600L; // 1 hour
    private static final long MAX_CLOCK_SKEW_SECONDS = 30L;

    private final byte[] secretKeyBytes;
    private final long ttlSeconds;

    public TokenService() {
        this(loadSecretFromEnvironmentOrDotEnv(), DEFAULT_TTL_SECONDS);
    }

    public TokenService(byte[] secretKeyBytes, long ttlSeconds) {
        if (secretKeyBytes == null || secretKeyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "API_TOKEN_SECRET must be at least " + MIN_SECRET_BYTES + " bytes long.");
        }
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("Token TTL must be greater than 0 seconds.");
        }
        this.secretKeyBytes = secretKeyBytes.clone();
        this.ttlSeconds = ttlSeconds;
    }

    public long getTtlSeconds() {
        return ttlSeconds;
    }

    /**
     * Generates an HMAC-SHA256 signed token containing userId, role, issuedAt, and expiresAt.
     */
    public String generateToken(int userId, String role) {
        if (userId <= 0) {
            throw new IllegalArgumentException("User ID must be positive.");
        }
        if (role == null || role.trim().isEmpty()) {
            throw new IllegalArgumentException("Role cannot be null or blank.");
        }
        String normalizedRole = role.trim().toUpperCase();
        if (!isSupportedRole(normalizedRole)) {
            throw new IllegalArgumentException("Unsupported role: " + normalizedRole);
        }

        long issuedAt = Instant.now().getEpochSecond();
        long expiresAt = issuedAt + ttlSeconds;
        String payload = userId + ":" + normalizedRole + ":" + issuedAt + ":" + expiresAt;

        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        byte[] signature = sign(encodedPayload.getBytes(StandardCharsets.US_ASCII));
        String encodedSignature = Base64.getUrlEncoder().withoutPadding().encodeToString(signature);

        return encodedPayload + "." + encodedSignature;
    }

    /**
     * Verifies an HMAC-SHA256 signed token and returns the authenticated AuthContext.
     * Throws ApiException(401, ...) for missing, malformed, tampered, or expired tokens.
     */
    public AuthContext verifyToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            throw new ApiException(401, "Missing authentication token.");
        }

        String trimmed = token.trim();
        int dotIndex = trimmed.indexOf('.');
        if (dotIndex <= 0 || dotIndex != trimmed.lastIndexOf('.') || dotIndex == trimmed.length() - 1) {
            throw new ApiException(401, "Invalid authentication token format.");
        }

        String encodedPayload = trimmed.substring(0, dotIndex);
        String encodedSignature = trimmed.substring(dotIndex + 1);

        byte[] actualSignature;
        byte[] payloadBytes;
        try {
            actualSignature = Base64.getUrlDecoder().decode(encodedSignature);
            payloadBytes = Base64.getUrlDecoder().decode(encodedPayload);
        } catch (IllegalArgumentException e) {
            throw new ApiException(401, "Malformed authentication token.");
        }

        byte[] expectedSignature = sign(encodedPayload.getBytes(StandardCharsets.US_ASCII));
        if (!MessageDigest.isEqual(expectedSignature, actualSignature)) {
            throw new ApiException(401, "Invalid authentication token signature.");
        }

        String payload = new String(payloadBytes, StandardCharsets.UTF_8);
        String[] parts = payload.split(":", -1);
        if (parts.length != 4) {
            throw new ApiException(401, "Malformed authentication token payload.");
        }

        int userId;
        long issuedAt;
        long expiresAt;
        try {
            userId = Integer.parseInt(parts[0]);
            issuedAt = Long.parseLong(parts[2]);
            expiresAt = Long.parseLong(parts[3]);
        } catch (NumberFormatException e) {
            throw new ApiException(401, "Malformed authentication token claims.");
        }

        String normalizedRole = (parts[1] == null) ? "" : parts[1].trim().toUpperCase();
        if (userId <= 0 || !isSupportedRole(normalizedRole)
                || issuedAt <= 0 || expiresAt <= 0 || expiresAt <= issuedAt) {
            throw new ApiException(401, "Invalid authentication token claims.");
        }

        long now = Instant.now().getEpochSecond();
        if (issuedAt > now && (issuedAt - now) > MAX_CLOCK_SKEW_SECONDS) {
            throw new ApiException(401, "Authentication token issued in the future.");
        }
        if (now >= expiresAt) {
            throw new ApiException(401, "Authentication token has expired.");
        }

        return new AuthContext(userId, normalizedRole);
    }

    private boolean isSupportedRole(String normalizedRole) {
        return "CUSTOMER".equals(normalizedRole) || "PHARMACY".equals(normalizedRole);
    }

    private byte[] sign(byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretKeyBytes, HMAC_ALGORITHM));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Token signing failed.", e);
        }
    }

    private static byte[] loadSecretFromEnvironmentOrDotEnv() {
        String secret = System.getenv("API_TOKEN_SECRET");
        if (secret == null || secret.trim().isEmpty()) {
            secret = readKeyFromDotEnv("API_TOKEN_SECRET");
        }
        if (secret == null || secret.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Missing API_TOKEN_SECRET. Set it as an environment variable or in a local .env file.");
        }
        return secret.trim().getBytes(StandardCharsets.UTF_8);
    }

    private static String readKeyFromDotEnv(String targetKey) {
        Path envPath = Paths.get(".env");
        if (!Files.exists(envPath)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(envPath);
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                if (!targetKey.equals(key)) {
                    continue;
                }
                String val = line.substring(eq + 1).trim();
                if (val.length() >= 2 &&
                        ((val.startsWith("\"") && val.endsWith("\""))
                        || (val.startsWith("'") && val.endsWith("'")))) {
                    val = val.substring(1, val.length() - 1);
                }
                return val;
            }
        } catch (IOException ignored) {
            return null;
        }
        return null;
    }
}
