package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.medfinder.api.ApiExecutorFactory;
import com.medfinder.api.ApiServer;
import com.medfinder.api.HttpHelper;
import com.medfinder.security.RateLimiter;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApiServerTest {

    private ApiServer apiServer;
    private int port;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        HttpHelper.setAllowedOrigins("*");
        apiServer = new ApiServer("127.0.0.1", 0, TestDatabaseSupport.TEST_SECRET, 3600L);
        apiServer.start();
        port = apiServer.getPort();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        HttpHelper.setAllowedOrigins("*");
        if (apiServer != null) {
            apiServer.stop();
        }
    }

    @Test
    void healthUnknownRoutesUnsupportedMethodsAndShutdown() throws Exception {
        assertTrue(port > 0);

        // Health endpoint & security headers
        HttpResponse<String> health = send("GET", "/api/health", null, null);
        assertEquals(200, health.statusCode());
        assertTrue(health.body().contains("\"status\":\"UP\""));
        assertFalse(health.body().contains("DB_PASSWORD"));
        assertSecurityHeaders(health, true);

        // 405 Method Not Allowed & security headers on error response
        HttpResponse<String> healthPost = send("POST", "/api/health", "{}", null);
        assertEquals(405, healthPost.statusCode());
        assertSecurityHeaders(healthPost, true);

        // Unknown route & unsupported methods
        HttpResponse<String> notFound = send("GET", "/api/does-not-exist", null, null);
        assertEquals(404, notFound.statusCode());
        assertSecurityHeaders(notFound, true);
        assertFalse(notFound.body().contains("Exception"));

        assertEquals(405, send("GET", "/api/auth/login", null, null).statusCode());
        assertEquals(405, send("POST", "/api/medicines/search?name=para", null, null).statusCode());

        // Protected route without token -> 401 with security & CORS headers
        HttpResponse<String> unauth = send("GET", "/api/reservations/customer", null, null);
        assertEquals(401, unauth.statusCode());
        assertSecurityHeaders(unauth, true);
        assertEquals("*", unauth.headers().firstValue("Access-Control-Allow-Origin").orElse(""));

        // Port conflict
        ApiServer conflicting = new ApiServer("127.0.0.1", port, TestDatabaseSupport.TEST_SECRET, 3600L);
        try {
            assertThrows(IOException.class, conflicting::start);
        } finally {
            conflicting.stop();
        }

        // Graceful shutdown
        apiServer.stop();
        assertThrows(IOException.class, () -> send("GET", "/api/health", null, null));
    }

    @Test
    void corsPreflightIncludesPatchAndEnforcesAllowedOrigins() throws Exception {
        // Default development policy ("*") on PATCH reservation route without auth token
        HttpResponse<String> patchPreflight = send(
                "OPTIONS", "/api/reservations/1/approve", null, "http://localhost:3000");
        assertEquals(204, patchPreflight.statusCode());
        assertSecurityHeaders(patchPreflight, false);
        assertEquals("*", patchPreflight.headers().firstValue("Access-Control-Allow-Origin").orElse(""));

        String allowMethods = patchPreflight.headers().firstValue("Access-Control-Allow-Methods").orElse("");
        assertTrue(allowMethods.contains("GET"));
        assertTrue(allowMethods.contains("POST"));
        assertTrue(allowMethods.contains("PATCH"));
        assertTrue(allowMethods.contains("OPTIONS"));
        assertFalse(allowMethods.contains("PUT"));
        assertTrue(allowMethods.contains("DELETE"));

        String allowHeaders = patchPreflight.headers().firstValue("Access-Control-Allow-Headers").orElse("");
        assertTrue(allowHeaders.contains("Authorization"));
        assertTrue(allowHeaders.contains("Content-Type"));
        assertTrue(patchPreflight.headers().firstValue("Access-Control-Allow-Credentials").isEmpty());

        // OPTIONS on other routes also returns 204 without auth
        assertEquals(204, send("OPTIONS", "/api/auth/login", null, null).statusCode());
        assertEquals(204, send("OPTIONS", "/api/medicines/search", null, null).statusCode());

        // Actual protected PATCH request still requires auth token (401)
        assertEquals(401, send("PATCH", "/api/reservations/1/approve", null, null).statusCode());

        // Restricted origin allowlist
        HttpHelper.setAllowedOrigins("https://app.example.com, http://localhost:5173");

        HttpResponse<String> allowedResp = send(
                "OPTIONS", "/api/reservations/1/cancel", null, "https://app.example.com");
        assertEquals(204, allowedResp.statusCode());
        assertEquals("https://app.example.com",
                allowedResp.headers().firstValue("Access-Control-Allow-Origin").orElse(""));
        assertEquals("Origin", allowedResp.headers().firstValue("Vary").orElse(""));

        HttpResponse<String> disallowedResp = send(
                "OPTIONS", "/api/reservations/1/cancel", null, "https://evil.example.com");
        assertEquals(204, disallowedResp.statusCode());
        assertTrue(disallowedResp.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
    }

    @Test
    void authEndpointsEnforceRateLimitsWith429AndRetryAfterWithoutAffectingOptionsOrSearch() throws Exception {
        RateLimiter loginLimiter = new RateLimiter(2, 60);
        RateLimiter regLimiter = new RateLimiter(2, 60);
        ApiServer limitedServer = new ApiServer(
                "127.0.0.1", 0, TestDatabaseSupport.TEST_SECRET, 3600L, loginLimiter, regLimiter);
        limitedServer.start();
        int limitedPort = limitedServer.getPort();
        try {
            // OPTIONS preflight must not consume rate-limit capacity
            for (int i = 0; i < 4; i++) {
                HttpResponse<String> opt = sendToPort(
                        limitedPort, "OPTIONS", "/api/auth/login", null, "http://localhost:3000");
                assertEquals(204, opt.statusCode());
            }

            // Malformed requests count toward limit (400 twice, then 429)
            assertEquals(400, sendToPort(limitedPort, "POST", "/api/auth/login", "{bad", null).statusCode());
            assertEquals(400, sendToPort(limitedPort, "POST", "/api/auth/login", "{bad", null).statusCode());

            HttpResponse<String> login429 = sendToPort(limitedPort, "POST", "/api/auth/login", "{bad", null);
            assertEquals(429, login429.statusCode());
            assertSecurityHeaders(login429, true);
            long retryAfter = Long.parseLong(login429.headers().firstValue("Retry-After").orElse("0"));
            assertTrue(retryAfter >= 1 && retryAfter <= 60);
            JsonObject errObj = JsonParser.parseString(login429.body()).getAsJsonObject();
            assertEquals(429, errObj.get("status").getAsInt());
            assertEquals("Too Many Requests", errObj.get("error").getAsString());
            assertTrue(errObj.get("message").getAsString().contains("Too many requests"));

            // Customer registration has its own independent counter
            assertEquals(400, sendToPort(limitedPort, "POST", "/api/auth/register/customer", "{}", null).statusCode());
            assertEquals(400, sendToPort(limitedPort, "POST", "/api/auth/register/customer", "{}", null).statusCode());
            HttpResponse<String> custReg429 = sendToPort(
                    limitedPort, "POST", "/api/auth/register/customer", "{}", null);
            assertEquals(429, custReg429.statusCode());
            assertTrue(custReg429.headers().firstValue("Retry-After").isPresent());

            // Pharmacy registration has its own independent counter
            assertEquals(400, sendToPort(limitedPort, "POST", "/api/auth/register/pharmacy", "{}", null).statusCode());
            assertEquals(400, sendToPort(limitedPort, "POST", "/api/auth/register/pharmacy", "{}", null).statusCode());
            HttpResponse<String> pharmReg429 = sendToPort(
                    limitedPort, "POST", "/api/auth/register/pharmacy", "{}", null);
            assertEquals(429, pharmReg429.statusCode());
            assertTrue(pharmReg429.headers().firstValue("Retry-After").isPresent());

            // Health & Search endpoints remain unaffected by auth rate limits
            assertEquals(200, sendToPort(limitedPort, "GET", "/api/health", null, null).statusCode());
            assertEquals(400, sendToPort(limitedPort, "GET", "/api/medicines/search", null, null).statusCode());
        } finally {
            limitedServer.stop();
        }
    }

    @Test
    void invalidLoginReturns401BeforeRateLimitAnd429AfterLimit() throws Exception {
        TestDatabaseSupport.requireIsolatedTestDatabase();
        RateLimiter loginLimiter = new RateLimiter(2, 60);
        RateLimiter regLimiter = new RateLimiter(2, 60);
        ApiServer limitedServer = new ApiServer(
                "127.0.0.1", 0, TestDatabaseSupport.TEST_SECRET, 3600L, loginLimiter, regLimiter);
        limitedServer.start();
        int limitedPort = limitedServer.getPort();
        try {
            String creds = "{\"usernameOrEmail\":\"no_such_user_rl@example.com\",\"password\":\"WrongPass#123\"}";
            assertEquals(401, sendToPort(limitedPort, "POST", "/api/auth/login", creds, null).statusCode());
            assertEquals(401, sendToPort(limitedPort, "POST", "/api/auth/login", creds, null).statusCode());
            assertEquals(429, sendToPort(limitedPort, "POST", "/api/auth/login", creds, null).statusCode());
        } finally {
            limitedServer.stop();
        }
    }

    @Test
    void oversizedBodyReturns413AndRepeatedStopIsSafe() throws Exception {
        String oversizedBody = "{\"username\":\"" + "a".repeat(HttpHelper.MAX_BODY_BYTES + 100) + "\"}";
        HttpResponse<String> tooLarge = send("POST", "/api/auth/login", oversizedBody, null);
        assertEquals(413, tooLarge.statusCode());
        assertSecurityHeaders(tooLarge, true);

        // Server remains healthy after 413 and malformed JSON
        assertEquals(400, send("POST", "/api/auth/login", "{bad", null).statusCode());
        assertEquals(200, send("GET", "/api/health", null, null).statusCode());

        // Repeated stop() is safe and idempotent
        apiServer.stop();
        apiServer.stop();
        assertThrows(IOException.class, () -> send("GET", "/api/health", null, null));
    }

    @Test
    void saturatedConcurrencyGateReturns503ImmediatelyAndRecoversAfterCompletion() throws Exception {
        CountDownLatch firstEntered = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);

        ApiServer saturatedServer = new ApiServer(
                "127.0.0.1", 0, TestDatabaseSupport.TEST_SECRET, 3600L,
                new RateLimiter(5, 60), new RateLimiter(5, 60), 1, 1, 2) {
            @Override
            protected void registerAdditionalRoutes(HttpServer httpServer) {
                httpServer.createContext("/test/hold", wrapWithConcurrencyGate(exchange -> {
                    firstEntered.countDown();
                    try {
                        releaseFirst.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    HttpHelper.sendJson(exchange, 200, Map.of("status", "released"));
                }));
            }
        };

        saturatedServer.start();
        int satPort = saturatedServer.getPort();
        try {
            // 1-2. Hold the single active permit in /test/hold
            CompletableFuture<HttpResponse<String>> firstFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return sendToPort(satPort, "GET", "/test/hold", null, null);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            assertTrue(firstEntered.await(2, TimeUnit.SECONDS));

            // 3-7. Second request while permit is occupied -> immediate 503 with JSON, security & CORS headers, no Retry-After
            HttpResponse<String> overloaded = sendToPort(
                    satPort, "GET", "/api/health", null, "http://localhost:3000");
            assertEquals(503, overloaded.statusCode());
            assertSecurityHeaders(overloaded, true);
            assertEquals("*", overloaded.headers().firstValue("Access-Control-Allow-Origin").orElse(""));
            assertTrue(overloaded.headers().firstValue("Retry-After").isEmpty());

            JsonObject errObj = JsonParser.parseString(overloaded.body()).getAsJsonObject();
            assertEquals(503, errObj.get("status").getAsInt());
            assertEquals("Service Unavailable", errObj.get("error").getAsString());
            assertTrue(errObj.get("message").getAsString().contains("overloaded"));

            // 8. Release first request and verify it completes with 200
            releaseFirst.countDown();
            HttpResponse<String> firstResp = firstFuture.get(5, TimeUnit.SECONDS);
            assertEquals(200, firstResp.statusCode());

            // 9-10. Permit is released -> subsequent request succeeds with 200
            HttpResponse<String> recovered = sendToPort(satPort, "GET", "/api/health", null, null);
            assertEquals(200, recovered.statusCode());
        } finally {
            releaseFirst.countDown();
            saturatedServer.stop();
        }
    }

    @Test
    void executorQueueSaturationTriggersDispatcher503WithoutRunningAppHandler() throws Exception {
        // threadPoolSize=1 => 3 bounded executor workers (1+2), maxQueuedRequests=1 => 4 tasks fill workers+queue
        CountDownLatch workersEntered = new CountDownLatch(3);
        CountDownLatch releaseWorkers = new CountDownLatch(1);
        AtomicBoolean guardedInvokedOnRejection = new AtomicBoolean(false);
        AtomicBoolean guardedRanOnWorker = new AtomicBoolean(false);

        ApiServer queueSatServer = new ApiServer(
                "127.0.0.1", 0, TestDatabaseSupport.TEST_SECRET, 3600L,
                new RateLimiter(5, 60), new RateLimiter(5, 60), 1, 1, 2) {
            @Override
            protected void registerAdditionalRoutes(HttpServer httpServer) {
                // Raw route without concurrency gate to occupy all 3 workers + 1 queue slot
                httpServer.createContext("/test/occupy-worker", exchange -> {
                    workersEntered.countDown();
                    try {
                        releaseWorkers.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    HttpHelper.sendJson(exchange, 200, Map.of("status", "ok"));
                });
                httpServer.createContext("/test/guarded", wrapWithConcurrencyGate(exchange -> {
                    guardedInvokedOnRejection.set(true);
                    guardedRanOnWorker.set(ApiExecutorFactory.isApiWorkerThread());
                    HttpHelper.sendJson(exchange, 200, Map.of("status", "guarded-ok"));
                }));
            }
        };

        // Use dedicated client with explicit request timeout to prove the client never hangs
        HttpClient boundedClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        queueSatServer.start();
        int satPort = queueSatServer.getPort();
        List<CompletableFuture<HttpResponse<String>>> occupiedFutures = new ArrayList<>();
        try {
            // 1. Occupy all 3 executor worker threads
            for (int i = 0; i < 3; i++) {
                occupiedFutures.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        HttpRequest req = HttpRequest.newBuilder()
                                .uri(URI.create("http://127.0.0.1:" + satPort + "/test/occupy-worker"))
                                .timeout(Duration.ofSeconds(10))
                                .GET().build();
                        return boundedClient.send(req, HttpResponse.BodyHandlers.ofString());
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }));
            }
            assertTrue(workersEntered.await(3, TimeUnit.SECONDS));

            // 2. Fill the 1-slot bounded ArrayBlockingQueue
            occupiedFutures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    HttpRequest req = HttpRequest.newBuilder()
                            .uri(URI.create("http://127.0.0.1:" + satPort + "/test/occupy-worker"))
                            .timeout(Duration.ofSeconds(10))
                            .GET().build();
                    return boundedClient.send(req, HttpResponse.BodyHandlers.ofString());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (queueSatServer.getQueuedTaskCount() < 1 && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }
            assertEquals(1, queueSatServer.getQueuedTaskCount());

            // 3. 5th HTTP request hits SafeOverloadRejectionHandler on dispatcher thread -> immediate 503
            HttpRequest overflowReq = HttpRequest.newBuilder()
                    .uri(URI.create("http://127.0.0.1:" + satPort + "/test/guarded"))
                    .header("Origin", "http://localhost:3000")
                    .timeout(Duration.ofSeconds(3))
                    .GET().build();
            HttpResponse<String> overflowResp = boundedClient.send(
                    overflowReq, HttpResponse.BodyHandlers.ofString());
            assertEquals(503, overflowResp.statusCode());
            assertFalse(guardedInvokedOnRejection.get());
            assertSecurityHeaders(overflowResp, true);
            assertEquals("*", overflowResp.headers().firstValue("Access-Control-Allow-Origin").orElse(""));
            assertTrue(overflowResp.headers().firstValue("Retry-After").isEmpty());
            JsonObject errObj = JsonParser.parseString(overflowResp.body()).getAsJsonObject();
            assertEquals(503, errObj.get("status").getAsInt());
            assertEquals("Service Unavailable", errObj.get("error").getAsString());

            // 4. Release occupied workers & verify all 4 complete with 200
            releaseWorkers.countDown();
            for (CompletableFuture<HttpResponse<String>> f : occupiedFutures) {
                assertEquals(200, f.get(5, TimeUnit.SECONDS).statusCode());
            }

            // 5. Normal request succeeds on an API worker thread after capacity recovers
            HttpResponse<String> normalResp = boundedClient.send(
                    overflowReq, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, normalResp.statusCode());
            assertTrue(guardedInvokedOnRejection.get());
            assertTrue(guardedRanOnWorker.get());
        } finally {
            releaseWorkers.countDown();
            queueSatServer.stop();
        }
    }

    private void assertSecurityHeaders(HttpResponse<String> response, boolean expectJsonContentType) {
        assertEquals("nosniff", response.headers().firstValue("X-Content-Type-Options").orElse(""));
        assertEquals("DENY", response.headers().firstValue("X-Frame-Options").orElse(""));
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""));
        if (expectJsonContentType) {
            assertEquals("application/json; charset=UTF-8",
                    response.headers().firstValue("Content-Type").orElse(""));
        }
    }

    private HttpResponse<String> send(String method, String path, String body, String origin) throws Exception {
        return sendToPort(port, method, path, body, origin);
    }

    private HttpResponse<String> sendToPort(int targetPort, String method, String path,
                                            String body, String origin) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + targetPort + path));
        if (origin != null) {
            builder.header("Origin", origin);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
