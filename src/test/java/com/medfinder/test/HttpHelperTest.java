package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.api.HttpHelper;
import com.medfinder.dto.LoginRequest;
import com.medfinder.exception.ApiException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpHelperTest {

    private HttpServer server;
    private HttpClient client;
    private int port;

    @BeforeEach
    void setUp() throws IOException {
        HttpHelper.setAllowedOrigins("*");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/echo", exchange -> {
            try {
                LoginRequest req = HttpHelper.readJsonBody(exchange, LoginRequest.class);
                HttpHelper.sendJson(exchange, 200, req);
            } catch (Exception e) {
                HttpHelper.handleException(exchange, e);
            }
        });
        server.createContext("/boom", exchange ->
                HttpHelper.handleException(exchange, new RuntimeException("SECRET_SQL_STACK_DETAIL")));
        server.createContext("/api-error", exchange ->
                HttpHelper.handleException(exchange, new ApiException(404, "Item not found.")));
        server.start();
        port = server.getAddress().getPort();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        HttpHelper.setAllowedOrigins("*");
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void rejectsNullArgumentsAndReturnsUnknownForNullExchangeClientIp() {
        assertThrows(IllegalArgumentException.class, () -> HttpHelper.readJsonBody(null, LoginRequest.class));
        assertEquals("unknown", HttpHelper.resolveClientIp(null));
    }

    @Test
    void rejectsEmptyMalformedAndOversizedRequestBodies() throws Exception {
        HttpResponse<String> empty = post("/echo", "   ");
        assertEquals(400, empty.statusCode());
        assertTrue(empty.body().contains("empty"));

        HttpResponse<String> malformed = post("/echo", "{bad-json");
        assertEquals(400, malformed.statusCode());
        assertTrue(malformed.body().contains("Malformed JSON"));

        String oversized = "{\"usernameOrEmail\":\"" + "a".repeat(HttpHelper.MAX_BODY_BYTES + 128) + "\"}";
        HttpResponse<String> tooLarge = post("/echo", oversized);
        assertEquals(413, tooLarge.statusCode());
    }

    @Test
    void handleExceptionNeverLeaksInternalDetailsAndFormatsApiException() throws Exception {
        HttpResponse<String> boom = get("/boom");
        assertEquals(500, boom.statusCode());
        assertTrue(boom.body().contains("An unexpected error occurred."));
        assertFalse(boom.body().contains("SECRET_SQL_STACK_DETAIL"));
        assertFalse(boom.body().contains("RuntimeException"));

        HttpResponse<String> notFound = get("/api-error");
        assertEquals(404, notFound.statusCode());
        assertTrue(notFound.body().contains("Item not found."));
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .GET()
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }
}
