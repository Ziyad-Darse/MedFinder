package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.medfinder.controller.AuthController;
import com.medfinder.security.AuthContext;
import com.medfinder.security.TokenService;
import com.medfinder.service.AuthService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthControllerTest {

    private HttpServer server;
    private int port;
    private HttpClient client;
    private TokenService tokenService;
    private final List<Integer> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        TestDatabaseSupport.requireIsolatedTestDatabase();
        tokenService = new TokenService(TestDatabaseSupport.TEST_SECRET, 3600);
        AuthController controller = new AuthController(new AuthService(), tokenService);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/auth", controller);
        server.start();
        port = server.getAddress().getPort();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        if (!createdUserIds.isEmpty()) {
            TestDatabaseSupport.cleanupAndVerify(List.of(), List.of(), List.of(), createdUserIds);
            createdUserIds.clear();
        }
    }

    @Test
    void customerAndPharmacyRegistrationAndLoginFlow() throws Exception {
        String runId = "junit_auth_" + System.currentTimeMillis();
        String custUser = "jc_" + runId;
        String custEmail = "jc_" + runId + "@example.com";
        String custPass = "CustomerPass#2026";

        String custJson = String.format(
                "{\"username\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"phoneNumber\":\"+251911111111\",\"address\":\"Bole\"}",
                custUser, custEmail, custPass);
        HttpResponse<String> custReg = post("/api/auth/register/customer", custJson);
        assertEquals(201, custReg.statusCode());
        assertFalse(custReg.body().contains(custPass));
        assertFalse(custReg.body().contains("pbkdf2"));

        JsonObject custObj = JsonParser.parseString(custReg.body()).getAsJsonObject();
        AuthContext custCtx = tokenService.verifyToken(custObj.get("token").getAsString());
        createdUserIds.add(custCtx.getUserId());
        assertEquals("CUSTOMER", custCtx.getRole());

        // Customer login
        String custLoginJson = String.format("{\"usernameOrEmail\":\"%s\",\"password\":\"%s\"}", custEmail, custPass);
        HttpResponse<String> custLogin = post("/api/auth/login", custLoginJson);
        assertEquals(200, custLogin.statusCode());
        assertFalse(custLogin.body().contains(custPass));

        // Pharmacy registration
        String pharmUser = "jp_" + runId;
        String pharmEmail = "jp_" + runId + "@example.com";
        String pharmPass = "PharmacyPass#2026";
        String pharmJson = String.format(
                "{\"username\":\"%s\",\"loginEmail\":\"%s\",\"password\":\"%s\",\"pharmacyName\":\"MedPharm %s\",\"address\":\"Piazza\",\"phoneNumber\":\"+251112223344\",\"contactEmail\":\"pub_%s@pharm.com\",\"openingHours\":\"08:00-22:00\"}",
                pharmUser, pharmEmail, pharmPass, runId, runId);
        HttpResponse<String> pharmReg = post("/api/auth/register/pharmacy", pharmJson);
        assertEquals(201, pharmReg.statusCode());
        assertFalse(pharmReg.body().contains(pharmPass));

        JsonObject pharmObj = JsonParser.parseString(pharmReg.body()).getAsJsonObject();
        AuthContext pharmCtx = tokenService.verifyToken(pharmObj.get("token").getAsString());
        createdUserIds.add(pharmCtx.getUserId());
        assertEquals("PHARMACY", pharmCtx.getRole());

        // Pharmacy login
        String pharmLoginJson = String.format("{\"usernameOrEmail\":\"%s\",\"password\":\"%s\"}", pharmUser, pharmPass);
        HttpResponse<String> pharmLogin = post("/api/auth/login", pharmLoginJson);
        assertEquals(200, pharmLogin.statusCode());

        // Invalid credentials -> 401
        HttpResponse<String> badLogin = post("/api/auth/login",
                String.format("{\"usernameOrEmail\":\"%s\",\"password\":\"WrongPass#1\"}", custEmail));
        assertEquals(401, badLogin.statusCode());

        // Duplicate username -> 409
        HttpResponse<String> dupUser = post("/api/auth/register/customer",
                String.format("{\"username\":\"%s\",\"email\":\"other_%s@example.com\",\"password\":\"%s\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}",
                        custUser, runId, custPass));
        assertEquals(409, dupUser.statusCode());

        // Duplicate email -> 409
        HttpResponse<String> dupEmail = post("/api/auth/register/customer",
                String.format("{\"username\":\"other_%s\",\"email\":\"%s\",\"password\":\"%s\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}",
                        runId, custEmail, custPass));
        assertEquals(409, dupEmail.statusCode());
    }

    @Test
    void rejectsInvalidInputsMalformedJsonAndEmptyBody() throws Exception {
        assertEquals(400, post("/api/auth/login", "{bad-json").statusCode());
        assertEquals(400, post("/api/auth/login", "   ").statusCode());
        assertEquals(400, post("/api/auth/login", "{\"usernameOrEmail\":\"\",\"password\":\"123\"}").statusCode());

        // Invalid email & weak password
        assertEquals(400, post("/api/auth/register/customer",
                "{\"username\":\"abc\",\"email\":\"bad@domain\",\"password\":\"StrongPass1\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}")
                .statusCode());
        assertEquals(400, post("/api/auth/register/customer",
                "{\"username\":\"abc\",\"email\":\"abc@example.com\",\"password\":\"short\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}")
                .statusCode());
        assertEquals(400, post("/api/auth/register/customer",
                "{\"username\":\"   \",\"email\":\"abc@example.com\",\"password\":\"StrongPass1\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}")
                .statusCode());

        // Oversized customer & login inputs -> 400
        assertEquals(400, post("/api/auth/register/customer",
                String.format("{\"username\":\"%s\",\"email\":\"ok@example.com\",\"password\":\"StrongPass1\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}",
                        "u".repeat(51))).statusCode());
        assertEquals(400, post("/api/auth/register/customer",
                String.format("{\"username\":\"okuser\",\"email\":\"%s@example.com\",\"password\":\"StrongPass1\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}",
                        "a".repeat(243))).statusCode()); // 243 + 12 = 255
        assertEquals(400, post("/api/auth/register/customer",
                String.format("{\"username\":\"okuser\",\"email\":\"ok@example.com\",\"password\":\"%s\",\"phoneNumber\":\"091\",\"address\":\"Bole\"}",
                        "P".repeat(129))).statusCode());
        assertEquals(400, post("/api/auth/register/customer",
                String.format("{\"username\":\"okuser\",\"email\":\"ok@example.com\",\"password\":\"StrongPass1\",\"phoneNumber\":\"%s\",\"address\":\"Bole\"}",
                        "1".repeat(21))).statusCode());
        assertEquals(400, post("/api/auth/register/customer",
                String.format("{\"username\":\"okuser\",\"email\":\"ok@example.com\",\"password\":\"StrongPass1\",\"phoneNumber\":\"091\",\"address\":\"%s\"}",
                        "a".repeat(256))).statusCode());
        assertEquals(400, post("/api/auth/login",
                String.format("{\"usernameOrEmail\":\"%s\",\"password\":\"StrongPass1\"}", "a".repeat(255))).statusCode());
        assertEquals(400, post("/api/auth/login",
                String.format("{\"usernameOrEmail\":\"okuser\",\"password\":\"%s\"}", "P".repeat(129))).statusCode());

        // Oversized pharmacy inputs -> 400
        assertEquals(400, post("/api/auth/register/pharmacy",
                String.format("{\"username\":\"okp\",\"loginEmail\":\"p@example.com\",\"password\":\"StrongPass1\",\"pharmacyName\":\"%s\",\"address\":\"Bole\",\"phoneNumber\":\"091\",\"contactEmail\":\"c@example.com\",\"openingHours\":\"08-20\"}",
                        "P".repeat(121))).statusCode());
        assertEquals(400, post("/api/auth/register/pharmacy",
                String.format("{\"username\":\"okp\",\"loginEmail\":\"p@example.com\",\"password\":\"StrongPass1\",\"pharmacyName\":\"Pharm\",\"address\":\"%s\",\"phoneNumber\":\"091\",\"contactEmail\":\"c@example.com\",\"openingHours\":\"08-20\"}",
                        "A".repeat(256))).statusCode());
        assertEquals(400, post("/api/auth/register/pharmacy",
                String.format("{\"username\":\"okp\",\"loginEmail\":\"p@example.com\",\"password\":\"StrongPass1\",\"pharmacyName\":\"Pharm\",\"address\":\"Bole\",\"phoneNumber\":\"%s\",\"contactEmail\":\"c@example.com\",\"openingHours\":\"08-20\"}",
                        "1".repeat(21))).statusCode());
        assertEquals(400, post("/api/auth/register/pharmacy",
                String.format("{\"username\":\"okp\",\"loginEmail\":\"p@example.com\",\"password\":\"StrongPass1\",\"pharmacyName\":\"Pharm\",\"address\":\"Bole\",\"phoneNumber\":\"091\",\"contactEmail\":\"%s@example.com\",\"openingHours\":\"08-20\"}",
                        "c".repeat(243))).statusCode());
        assertEquals(400, post("/api/auth/register/pharmacy",
                String.format("{\"username\":\"okp\",\"loginEmail\":\"p@example.com\",\"password\":\"StrongPass1\",\"pharmacyName\":\"Pharm\",\"address\":\"Bole\",\"phoneNumber\":\"091\",\"contactEmail\":\"c@example.com\",\"openingHours\":\"%s\"}",
                        "H".repeat(101))).statusCode());
    }

    @Test
    void acceptsBoundaryMaximumLengthsForCustomerAndPharmacy() throws Exception {
        String ts = String.valueOf(System.currentTimeMillis());
        String maxUser = ("u" + ts + "_").concat("x".repeat(50)).substring(0, 50);
        String maxEmail = ("c" + ts + "_" + "e".repeat(240)).substring(0, 242) + "@example.com"; // 254 chars
        String maxPass = "P".repeat(128);
        String maxPhone = "9".repeat(20);
        String maxAddr = "A".repeat(255);

        HttpResponse<String> custRes = post("/api/auth/register/customer",
                String.format("{\"username\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"phoneNumber\":\"%s\",\"address\":\"%s\"}",
                        maxUser, maxEmail, maxPass, maxPhone, maxAddr));
        assertEquals(201, custRes.statusCode());
        createdUserIds.add(JsonParser.parseString(custRes.body()).getAsJsonObject()
                .getAsJsonObject("user").get("userId").getAsInt());

        // Login with 128-char password
        assertEquals(200, post("/api/auth/login",
                String.format("{\"usernameOrEmail\":\"%s\",\"password\":\"%s\"}", maxEmail, maxPass)).statusCode());

        // Pharmacy boundary lengths
        String pharmUser = ("p" + ts + "_").concat("y".repeat(50)).substring(0, 50);
        String pharmLoginEmail = ("pl" + ts + "_" + "e".repeat(240)).substring(0, 242) + "@example.com";
        String pharmContactEmail = ("pc" + ts + "_" + "c".repeat(240)).substring(0, 242) + "@example.com";
        String maxPharmName = "N".repeat(120);
        String maxHours = "H".repeat(100);

        HttpResponse<String> pharmRes = post("/api/auth/register/pharmacy",
                String.format("{\"username\":\"%s\",\"loginEmail\":\"%s\",\"password\":\"%s\",\"pharmacyName\":\"%s\",\"address\":\"%s\",\"phoneNumber\":\"%s\",\"contactEmail\":\"%s\",\"openingHours\":\"%s\"}",
                        pharmUser, pharmLoginEmail, maxPass, maxPharmName, maxAddr, maxPhone, pharmContactEmail, maxHours));
        assertEquals(201, pharmRes.statusCode());
        createdUserIds.add(JsonParser.parseString(pharmRes.body()).getAsJsonObject()
                .getAsJsonObject("user").get("userId").getAsInt());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }
}
