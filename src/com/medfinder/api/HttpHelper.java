package com.medfinder.api;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.medfinder.dto.ErrorResponse;
import com.medfinder.exception.ApiException;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

public final class HttpHelper {

    public static final int MAX_BODY_BYTES = 64 * 1024; // 64 KB
    private static final String ALLOWED_METHODS = "GET, POST, PATCH, DELETE, OPTIONS";
    private static final String ALLOWED_HEADERS = "Content-Type, Authorization";
    private static final Gson GSON = new GsonBuilder().create();

    private static volatile boolean allowAllOrigins;
    private static volatile Set<String> allowedOrigins;

    static {
        setAllowedOrigins(loadAllowedOriginsSetting());
    }

    private HttpHelper() {
    }

    /**
     * Configures allowed CORS origins from a comma-separated list, or "*" / blank to allow all.
     */
    public static void setAllowedOrigins(String rawOrigins) {
        if (rawOrigins == null || rawOrigins.trim().isEmpty() || "*".equals(rawOrigins.trim())) {
            allowAllOrigins = true;
            allowedOrigins = Collections.emptySet();
            return;
        }
        Set<String> parsed = new HashSet<>();
        for (String part : rawOrigins.split(",")) {
            String trimmed = part.trim();
            if ("*".equals(trimmed)) {
                allowAllOrigins = true;
                allowedOrigins = Collections.emptySet();
                return;
            }
            if (!trimmed.isEmpty()) {
                parsed.add(trimmed);
            }
        }
        allowAllOrigins = false;
        allowedOrigins = Collections.unmodifiableSet(parsed);
    }

    /**
     * Reads the HTTP request body safely (enforcing MAX_BODY_BYTES) and parses it as JSON.
     */
    public static <T> T readJsonBody(HttpExchange exchange, Class<T> targetClass) throws IOException {
        if (exchange == null || targetClass == null) {
            throw new IllegalArgumentException("Exchange and target class cannot be null.");
        }

        String rawJson = readBodyWithLimit(exchange.getRequestBody(), MAX_BODY_BYTES);
        if (rawJson.trim().isEmpty()) {
            throw new ApiException(400, "Request body cannot be empty.");
        }

        try {
            T parsed = GSON.fromJson(rawJson, targetClass);
            if (parsed == null) {
                throw new ApiException(400, "Request body cannot be empty.");
            }
            return parsed;
        } catch (JsonParseException e) {
            throw new ApiException(400, "Malformed JSON request body.");
        }
    }

    /**
     * Serializes a response object to JSON and sends it with standard security and CORS headers.
     */
    public static void sendJson(HttpExchange exchange, int statusCode, Object body) throws IOException {
        byte[] responseBytes = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        addStandardHeaders(exchange, headers);
        headers.set("Content-Type", "application/json; charset=UTF-8");

        exchange.sendResponseHeaders(statusCode, responseBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }

    /**
     * Sends an empty response (e.g., 204 No Content for OPTIONS preflight).
     */
    public static void sendEmpty(HttpExchange exchange, int statusCode) throws IOException {
        addStandardHeaders(exchange, exchange.getResponseHeaders());
        exchange.sendResponseHeaders(statusCode, -1);
        exchange.close();
    }

    /**
     * Converts ApiException or unexpected exceptions into safe ErrorResponse JSON payloads.
     * Never exposes stack traces, SQL details, or secrets.
     */
    public static void handleException(HttpExchange exchange, Exception e) throws IOException {
        if (e instanceof ApiException) {
            ApiException apiEx = (ApiException) e;
            int status = apiEx.getStatusCode();
            sendJson(exchange, status, new ErrorResponse(status, reasonPhrase(status), apiEx.getMessage()));
            return;
        }
        sendJson(exchange, 500, new ErrorResponse(500, "Internal Server Error", "An unexpected error occurred."));
    }

    /**
     * Sends HTTP 429 Too Many Requests with a Retry-After header and standard security/CORS headers.
     */
    public static void sendTooManyRequests(HttpExchange exchange, long retryAfterSeconds) throws IOException {
        long safeRetryAfter = Math.max(1L, retryAfterSeconds);
        exchange.getResponseHeaders().set("Retry-After", String.valueOf(safeRetryAfter));
        sendJson(exchange, 429, new ErrorResponse(
                429, "Too Many Requests", "Too many requests. Please try again later."));
    }

    /**
     * Sends HTTP 503 Service Unavailable with standard security and CORS headers.
     */
    public static void sendServiceUnavailable(HttpExchange exchange) throws IOException {
        sendJson(exchange, 503, new ErrorResponse(
                503, "Service Unavailable", "Server is temporarily overloaded. Please try again later."));
    }

    /**
     * Resolves the client IP directly from the socket remote address.
     * Does not trust X-Forwarded-For or X-Real-IP without an explicit trusted-proxy policy.
     */
    public static String resolveClientIp(HttpExchange exchange) {
        if (exchange == null || exchange.getRemoteAddress() == null
                || exchange.getRemoteAddress().getAddress() == null) {
            return "unknown";
        }
        String hostAddress = exchange.getRemoteAddress().getAddress().getHostAddress();
        return (hostAddress == null || hostAddress.trim().isEmpty()) ? "unknown" : hostAddress.trim();
    }

    /**
     * Extracts a Bearer token from the Authorization header or throws 401 ApiException.
     */
    public static String extractBearerToken(HttpExchange exchange) {
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        if (authHeader == null || authHeader.trim().isEmpty()) {
            throw new ApiException(401, "Missing Authorization header.");
        }
        String trimmed = authHeader.trim();
        if (trimmed.length() < 8 || !trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new ApiException(401, "Authorization header must use Bearer scheme.");
        }
        String token = trimmed.substring(7).trim();
        if (token.isEmpty()) {
            throw new ApiException(401, "Missing authentication token.");
        }
        return token;
    }

    private static String readBodyWithLimit(InputStream inputStream, int maxBytes) throws IOException {
        if (inputStream == null) {
            return "";
        }
        try (InputStream in = inputStream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int totalRead = 0;
            int bytesRead;
            while ((bytesRead = in.read(chunk)) != -1) {
                totalRead += bytesRead;
                if (totalRead > maxBytes) {
                    throw new ApiException(413, "Request body exceeds maximum allowed size.");
                }
                buffer.write(chunk, 0, bytesRead);
            }
            return buffer.toString(StandardCharsets.UTF_8);
        }
    }

    private static void addStandardHeaders(HttpExchange exchange, Headers responseHeaders) {
        responseHeaders.set("X-Content-Type-Options", "nosniff");
        responseHeaders.set("X-Frame-Options", "DENY");
        responseHeaders.set("Cache-Control", "no-store");
        responseHeaders.set("Access-Control-Allow-Methods", ALLOWED_METHODS);
        responseHeaders.set("Access-Control-Allow-Headers", ALLOWED_HEADERS);

        if (allowAllOrigins) {
            responseHeaders.set("Access-Control-Allow-Origin", "*");
        } else {
            String requestOrigin = (exchange == null) ? null : exchange.getRequestHeaders().getFirst("Origin");
            if (requestOrigin != null && allowedOrigins.contains(requestOrigin.trim())) {
                responseHeaders.set("Access-Control-Allow-Origin", requestOrigin.trim());
                responseHeaders.set("Vary", "Origin");
            }
        }
    }

    private static String loadAllowedOriginsSetting() {
        String env = System.getenv("API_ALLOWED_ORIGINS");
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        Path envPath = Paths.get(".env");
        if (!Files.exists(envPath)) {
            return "*";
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
                if (!"API_ALLOWED_ORIGINS".equals(line.substring(0, eq).trim())) {
                    continue;
                }
                String val = line.substring(eq + 1).trim();
                if (val.length() >= 2 &&
                        ((val.startsWith("\"") && val.endsWith("\""))
                        || (val.startsWith("'") && val.endsWith("'")))) {
                    val = val.substring(1, val.length() - 1);
                }
                return val.isEmpty() ? "*" : val;
            }
        } catch (IOException ignored) {
            return "*";
        }
        return "*";
    }
/**
     * Maps an HTTP status code to its standard human-readable reason phrase.
     *
     * @param status the HTTP status code
     * @return the corresponding HTTP reason phrase
     */
    private static String reasonPhrase(int status) {
        switch (status) {
            case 400: return "Bad Request";
            case 401: return "Unauthorized";
            case 403: return "Forbidden";
            case 404: return "Not Found";
            case 405: return "Method Not Allowed";
            case 409: return "Conflict";
            case 413: return "Payload Too Large";
            case 429: return "Too Many Requests";
            case 503: return "Service Unavailable";
            default: return (status >= 500) ? "Internal Server Error" : "Error";
        }
    }
}
