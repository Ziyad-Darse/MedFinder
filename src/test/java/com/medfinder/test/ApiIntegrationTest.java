package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.medfinder.api.ApiServer;
import com.medfinder.model.Medicine;
import com.medfinder.repository.InventoryRepository;
import com.medfinder.repository.MedicineRepository;
import com.medfinder.repository.PharmacyRepository;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApiIntegrationTest {

    private ApiServer apiServer;
    private int port;
    private HttpClient client;

    private final List<Integer> reservationIds = new ArrayList<>();
    private final List<Integer> pharmacyIds = new ArrayList<>();
    private final List<Integer> medicineIds = new ArrayList<>();
    private final List<Integer> userIds = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        TestDatabaseSupport.requireIsolatedTestDatabase();
        apiServer = new ApiServer("127.0.0.1", 0, TestDatabaseSupport.TEST_SECRET, 3600L);
        apiServer.start();
        port = apiServer.getPort();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (apiServer != null) {
            apiServer.stop();
        }
        if (!reservationIds.isEmpty() || !pharmacyIds.isEmpty()
                || !medicineIds.isEmpty() || !userIds.isEmpty()) {
            TestDatabaseSupport.cleanupAndVerify(reservationIds, pharmacyIds, medicineIds, userIds);
            reservationIds.clear();
            pharmacyIds.clear();
            medicineIds.clear();
            userIds.clear();
        }
    }

    @Test
    void completeEndToEndMobileApiWorkflow() throws Exception {
        String runId = "e2e_" + System.currentTimeMillis();
        PharmacyRepository pharmacyRepo = new PharmacyRepository();
        MedicineRepository medicineRepo = new MedicineRepository();
        InventoryRepository inventoryRepo = new InventoryRepository();

        // 1. Register a customer
        String custUser = "e2ec_" + runId;
        String custPass = "CustomerPass#2026";
        HttpResponse<String> custReg = send("POST", "/api/auth/register/customer", null, String.format(
                "{\"username\":\"%s\",\"email\":\"%s@example.com\",\"password\":\"%s\",\"phoneNumber\":\"+251911000001\",\"address\":\"Bole\"}",
                custUser, custUser, custPass));
        assertEquals(201, custReg.statusCode());
        int custId = JsonParser.parseString(custReg.body()).getAsJsonObject()
                .getAsJsonObject("user").get("userId").getAsInt();
        userIds.add(custId);

        // 2. Register two pharmacies
        String p1User = "e2ep1_" + runId;
        String p1Pass = "PharmPass1#2026";
        HttpResponse<String> p1Reg = send("POST", "/api/auth/register/pharmacy", null, String.format(
                "{\"username\":\"%s\",\"loginEmail\":\"%s@example.com\",\"password\":\"%s\",\"pharmacyName\":\"E2E Expensive %s\",\"address\":\"Bole\",\"phoneNumber\":\"+251110000001\",\"contactEmail\":\"c1_%s@p.com\",\"openingHours\":\"08:00-22:00\"}",
                p1User, p1User, p1Pass, runId, runId));
        assertEquals(201, p1Reg.statusCode());
        int p1OwnerId = JsonParser.parseString(p1Reg.body()).getAsJsonObject()
                .getAsJsonObject("user").get("userId").getAsInt();
        userIds.add(p1OwnerId);
        int pharm1Id = pharmacyRepo.findByOwnerUserId(p1OwnerId).getPharmacyId();
        pharmacyIds.add(pharm1Id);

        String p2User = "e2ep2_" + runId;
        String p2Pass = "PharmPass2#2026";
        HttpResponse<String> p2Reg = send("POST", "/api/auth/register/pharmacy", null, String.format(
                "{\"username\":\"%s\",\"loginEmail\":\"%s@example.com\",\"password\":\"%s\",\"pharmacyName\":\"E2E Cheapest %s\",\"address\":\"Piazza\",\"phoneNumber\":\"+251110000002\",\"contactEmail\":\"c2_%s@p.com\",\"openingHours\":\"09:00-21:00\"}",
                p2User, p2User, p2Pass, runId, runId));
        assertEquals(201, p2Reg.statusCode());
        int p2OwnerId = JsonParser.parseString(p2Reg.body()).getAsJsonObject()
                .getAsJsonObject("user").get("userId").getAsInt();
        userIds.add(p2OwnerId);
        int pharm2Id = pharmacyRepo.findByOwnerUserId(p2OwnerId).getPharmacyId();
        pharmacyIds.add(pharm2Id);

        // Seed shared medicine at both pharmacies with different prices and stock
        String medName = "E2EPara_" + runId;
        Medicine med = medicineRepo.createMedicine(medName, "500mg tablets", "Painkiller", "Julphar");
        medicineIds.add(med.getMedicineId());
        inventoryRepo.addInventory(pharm1Id, med.getMedicineId(), 40.00, 30);
        inventoryRepo.addInventory(pharm2Id, med.getMedicineId(), 25.50, 12);

        // 3. Log in as the customer
        HttpResponse<String> custLogin = send("POST", "/api/auth/login", null, String.format(
                "{\"usernameOrEmail\":\"%s\",\"password\":\"%s\"}", custUser, custPass));
        assertEquals(200, custLogin.statusCode());
        String custToken = JsonParser.parseString(custLogin.body()).getAsJsonObject().get("token").getAsString();

        // 4. Search for medicine
        String encodedMed = URLEncoder.encode(medName, StandardCharsets.UTF_8);
        HttpResponse<String> searchResp = send("GET", "/api/medicines/search?name=" + encodedMed, null, null);
        assertEquals(200, searchResp.statusCode());
        assertEquals(2, JsonParser.parseString(searchResp.body()).getAsJsonArray().size());

        // 5. Compare prices across pharmacies
        HttpResponse<String> compareResp = send("GET", "/api/medicines/compare?name=" + encodedMed, null, null);
        assertEquals(200, compareResp.statusCode());
        JsonArray compareArr = JsonParser.parseString(compareResp.body()).getAsJsonArray();
        assertEquals(2, compareArr.size());
        JsonObject cheapest = compareArr.get(0).getAsJsonObject();
        assertEquals(pharm2Id, cheapest.get("pharmacyId").getAsInt());
        assertEquals(0, new BigDecimal("25.50").compareTo(cheapest.get("price").getAsBigDecimal()));

        // 6. Create a reservation at cheapest pharmacy
        HttpResponse<String> createRes = send("POST", "/api/reservations", custToken, String.format(
                "{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":5}]}",
                pharm2Id, med.getMedicineId()));
        assertEquals(201, createRes.statusCode());
        int resId = JsonParser.parseString(createRes.body()).getAsJsonObject().get("reservationId").getAsInt();
        reservationIds.add(resId);

        // 7. Log in as pharmacy owner (cheapest pharmacy)
        HttpResponse<String> pharmLogin = send("POST", "/api/auth/login", null, String.format(
                "{\"usernameOrEmail\":\"%s\",\"password\":\"%s\"}", p2User, p2Pass));
        assertEquals(200, pharmLogin.statusCode());
        String pharm2Token = JsonParser.parseString(pharmLogin.body()).getAsJsonObject().get("token").getAsString();

        // 8. View incoming reservations
        HttpResponse<String> incomingResp = send("GET", "/api/reservations/pharmacy?status=PENDING", pharm2Token, null);
        assertEquals(200, incomingResp.statusCode());
        JsonArray incoming = JsonParser.parseString(incomingResp.body()).getAsJsonArray();
        assertEquals(1, incoming.size());
        assertEquals(resId, incoming.get(0).getAsJsonObject().get("reservationId").getAsInt());

        // 9. Approve reservation
        HttpResponse<String> approveResp = send("PATCH", "/api/reservations/" + resId + "/approve", pharm2Token, null);
        assertEquals(200, approveResp.statusCode());
        assertEquals("APPROVED", JsonParser.parseString(approveResp.body()).getAsJsonObject().get("status").getAsString());

        // 10. Verify inventory stock decreased (12 - 5 = 7)
        assertEquals(7, inventoryRepo.findInventoryItem(pharm2Id, med.getMedicineId()).getQuantityAvailable());

        // 11 & 12. Log in again as customer and verify updated reservation status
        HttpResponse<String> custRelogin = send("POST", "/api/auth/login", null, String.format(
                "{\"usernameOrEmail\":\"%s@example.com\",\"password\":\"%s\"}", custUser, custPass));
        assertEquals(200, custRelogin.statusCode());
        String custToken2 = JsonParser.parseString(custRelogin.body()).getAsJsonObject().get("token").getAsString();

        HttpResponse<String> detailResp = send("GET", "/api/reservations/" + resId, custToken2, null);
        assertEquals(200, detailResp.statusCode());
        assertEquals("APPROVED", JsonParser.parseString(detailResp.body()).getAsJsonObject().get("status").getAsString());

        // Also test rejection and cancellation workflows end-to-end
        HttpResponse<String> resForReject = send("POST", "/api/reservations", custToken2, String.format(
                "{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":1}]}",
                pharm2Id, med.getMedicineId()));
        assertEquals(201, resForReject.statusCode());
        int rejectId = JsonParser.parseString(resForReject.body()).getAsJsonObject().get("reservationId").getAsInt();
        reservationIds.add(rejectId);
        assertEquals(200, send("PATCH", "/api/reservations/" + rejectId + "/reject", pharm2Token, null).statusCode());

        HttpResponse<String> resForCancel = send("POST", "/api/reservations", custToken2, String.format(
                "{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":1}]}",
                pharm1Id, med.getMedicineId()));
        assertEquals(201, resForCancel.statusCode());
        int cancelId = JsonParser.parseString(resForCancel.body()).getAsJsonObject().get("reservationId").getAsInt();
        reservationIds.add(cancelId);
        assertEquals(200, send("PATCH", "/api/reservations/" + cancelId + "/cancel", custToken2, null).statusCode());
    }

    private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
