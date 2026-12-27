package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.medfinder.api.ApiServer;
import com.medfinder.model.Customer;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.User;
import com.medfinder.repository.CustomerRepository;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.repository.UserRepository;
import com.medfinder.security.TokenService;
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

class InventoryControllerTest {

    private ApiServer apiServer;
    private int port;
    private HttpClient client;
    private TokenService tokenService;

    private final List<Integer> pharmacyIds = new ArrayList<>();
    private final List<Integer> medicineIds = new ArrayList<>();
    private final List<Integer> userIds = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        TestDatabaseSupport.requireIsolatedTestDatabase();
        tokenService = new TokenService(TestDatabaseSupport.TEST_SECRET, 3600);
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
        if (!pharmacyIds.isEmpty() || !medicineIds.isEmpty() || !userIds.isEmpty()) {
            TestDatabaseSupport.cleanupAndVerify(List.of(), pharmacyIds, medicineIds, userIds);
            pharmacyIds.clear();
            medicineIds.clear();
            userIds.clear();
        }
    }

    @Test
    void pharmacyInventoryCatalogAuthorizationIsolationAndSearchIntegration() throws Exception {
        String runId = "junit_inv_" + System.currentTimeMillis();
        UserRepository userRepo = new UserRepository();
        CustomerRepository customerRepo = new CustomerRepository();
        PharmacyRepository pharmacyRepo = new PharmacyRepository();

        Customer cust = customerRepo.createCustomer(
                "jic_" + runId, "jic_" + runId + "@example.com", "Pass@123", "+251911000031", "Bole");
        userIds.add(cust.getUserId());

        Pharmacy pharm1 = pharmacyRepo.createPharmacy(
                "jip1_" + runId, "jip1_" + runId + "@example.com", "Pass@123",
                "Inv Pharm 1 " + runId, "Bole", "+251110000031", "ip1_" + runId + "@p.com", "08:00-22:00");
        pharmacyIds.add(pharm1.getPharmacyId());
        User p1Owner = userRepo.findByUsername("jip1_" + runId);
        if (p1Owner != null) userIds.add(p1Owner.getUserId());

        Pharmacy pharm2 = pharmacyRepo.createPharmacy(
                "jip2_" + runId, "jip2_" + runId + "@example.com", "Pass@123",
                "Inv Pharm 2 " + runId, "Piazza", "+251110000032", "ip2_" + runId + "@p.com", "09:00-21:00");
        pharmacyIds.add(pharm2.getPharmacyId());
        User p2Owner = userRepo.findByUsername("jip2_" + runId);
        if (p2Owner != null) userIds.add(p2Owner.getUserId());

        String custToken = tokenService.generateToken(cust.getUserId(), "CUSTOMER");
        String pharm1Token = tokenService.generateToken(p1Owner.getUserId(), "PHARMACY");
        String pharm2Token = tokenService.generateToken(p2Owner.getUserId(), "PHARMACY");

        // 1. Unauthorized -> 401
        assertEquals(401, send("POST", "/api/medicines/catalog", null, "{}").statusCode());
        assertEquals(401, send("GET", "/api/pharmacy/inventory", null, null).statusCode());
        assertEquals(401, send("POST", "/api/pharmacy/inventory", null, "{}").statusCode());
        assertEquals(401, send("PATCH", "/api/pharmacy/inventory/1/price", null, "{}").statusCode());
        assertEquals(401, send("PATCH", "/api/pharmacy/inventory/1/stock", null, "{}").statusCode());
        assertEquals(401, send("DELETE", "/api/pharmacy/inventory/1", null, null).statusCode());

        // 2. CUSTOMER role rejected -> 403
        assertEquals(403, send("POST", "/api/medicines/catalog", custToken,
                "{\"medicineName\":\"Blocked\",\"description\":\"\",\"category\":\"\",\"manufacturer\":\"\"}").statusCode());
        assertEquals(403, send("GET", "/api/pharmacy/inventory", custToken, null).statusCode());
        assertEquals(403, send("POST", "/api/pharmacy/inventory", custToken,
                "{\"medicineId\":1,\"price\":10.0,\"quantityAvailable\":5}").statusCode());
        assertEquals(403, send("PATCH", "/api/pharmacy/inventory/1/price", custToken, "{\"price\":10.0}").statusCode());
        assertEquals(403, send("PATCH", "/api/pharmacy/inventory/1/stock", custToken, "{\"quantityAvailable\":5}").statusCode());
        assertEquals(403, send("DELETE", "/api/pharmacy/inventory/1", custToken, null).statusCode());

        // 3. Invalid catalog creation -> 400
        assertEquals(400, send("POST", "/api/medicines/catalog", pharm1Token,
                "{\"medicineName\":\"   \",\"description\":\"Desc\"}").statusCode());

        // 4. Pharmacy creates medicine in shared catalog (201) & searches catalog (200)
        String medName = "InvMed_" + runId;
        HttpResponse<String> catCreate = send("POST", "/api/medicines/catalog", pharm1Token,
                String.format("{\"medicineName\":\"%s\",\"description\":\"500mg tabs\",\"category\":\"Painkiller\",\"manufacturer\":\"Julphar\"}",
                        medName));
        assertEquals(201, catCreate.statusCode());
        JsonObject catObj = JsonParser.parseString(catCreate.body()).getAsJsonObject();
        int medId = catObj.get("medicineId").getAsInt();
        medicineIds.add(medId);
        assertEquals(medName, catObj.get("medicineName").getAsString());

        HttpResponse<String> catSearch = send("GET",
                "/api/medicines/catalog?name=" + URLEncoder.encode(medName, StandardCharsets.UTF_8), null, null);
        assertEquals(200, catSearch.statusCode());
        assertEquals(1, JsonParser.parseString(catSearch.body()).getAsJsonArray().size());

        // 5. Invalid inventory inputs -> 400 / 404
        assertEquals(400, send("POST", "/api/pharmacy/inventory", pharm1Token,
                String.format("{\"medicineId\":%d,\"price\":-1.00,\"quantityAvailable\":10}", medId)).statusCode());
        assertEquals(400, send("POST", "/api/pharmacy/inventory", pharm1Token,
                String.format("{\"medicineId\":%d,\"price\":10.00,\"quantityAvailable\":-5}", medId)).statusCode());
        assertEquals(400, send("POST", "/api/pharmacy/inventory", pharm1Token,
                String.format("{\"medicineId\":%d,\"price\":10.00}", medId)).statusCode());
        assertEquals(404, send("POST", "/api/pharmacy/inventory", pharm1Token,
                "{\"medicineId\":99999999,\"price\":10.00,\"quantityAvailable\":5}").statusCode());

        // 6. Add inventory (201), duplicate rejected (409), list inventory (200)
        HttpResponse<String> addInv = send("POST", "/api/pharmacy/inventory", pharm1Token,
                String.format("{\"medicineId\":%d,\"price\":42.50,\"quantityAvailable\":15}", medId));
        assertEquals(201, addInv.statusCode());
        JsonObject invObj = JsonParser.parseString(addInv.body()).getAsJsonObject();
        assertEquals(pharm1.getPharmacyId(), invObj.get("pharmacyId").getAsInt());
        assertEquals(0, new BigDecimal("42.50").compareTo(invObj.get("price").getAsBigDecimal()));
        assertEquals(15, invObj.get("quantityAvailable").getAsInt());
        assertTrue(invObj.get("available").getAsBoolean());

        assertEquals(409, send("POST", "/api/pharmacy/inventory", pharm1Token,
                String.format("{\"medicineId\":%d,\"price\":50.00,\"quantityAvailable\":5}", medId)).statusCode());

        HttpResponse<String> listInv = send("GET", "/api/pharmacy/inventory", pharm1Token, null);
        assertEquals(200, listInv.statusCode());
        assertEquals(1, JsonParser.parseString(listInv.body()).getAsJsonArray().size());

        // 7. Update price & stock (sets exact stock, does not add!)
        assertEquals(400, send("PATCH", "/api/pharmacy/inventory/" + medId + "/price", pharm1Token,
                "{\"price\":-5.00}").statusCode());
        assertEquals(400, send("PATCH", "/api/pharmacy/inventory/" + medId + "/stock", pharm1Token,
                "{\"quantityAvailable\":-1}").statusCode());

        HttpResponse<String> updPrice = send("PATCH", "/api/pharmacy/inventory/" + medId + "/price", pharm1Token,
                "{\"price\":38.25}");
        assertEquals(200, updPrice.statusCode());
        assertEquals(0, new BigDecimal("38.25").compareTo(
                JsonParser.parseString(updPrice.body()).getAsJsonObject().get("price").getAsBigDecimal()));

        HttpResponse<String> updStock = send("PATCH", "/api/pharmacy/inventory/" + medId + "/stock", pharm1Token,
                "{\"quantityAvailable\":27}");
        assertEquals(200, updStock.statusCode());
        assertEquals(27, JsonParser.parseString(updStock.body()).getAsJsonObject().get("quantityAvailable").getAsInt());

        // 8. Pharmacy 2 isolation: cannot modify or delete Pharmacy 1's inventory (404)
        assertEquals(404, send("PATCH", "/api/pharmacy/inventory/" + medId + "/price", pharm2Token,
                "{\"price\":1.00}").statusCode());
        assertEquals(404, send("PATCH", "/api/pharmacy/inventory/" + medId + "/stock", pharm2Token,
                "{\"quantityAvailable\":0}").statusCode());
        assertEquals(404, send("DELETE", "/api/pharmacy/inventory/" + medId, pharm2Token, null).statusCode());

        // 9. Public customer search reflects updated price & stock
        HttpResponse<String> custSearch = send("GET",
                "/api/medicines/search?name=" + URLEncoder.encode(medName, StandardCharsets.UTF_8), null, null);
        assertEquals(200, custSearch.statusCode());
        JsonArray searchArr = JsonParser.parseString(custSearch.body()).getAsJsonArray();
        assertEquals(1, searchArr.size());
        JsonObject searchItem = searchArr.get(0).getAsJsonObject();
        assertEquals(0, new BigDecimal("38.25").compareTo(searchItem.get("price").getAsBigDecimal()));
        assertEquals(27, searchItem.get("availableQuantity").getAsInt());

        // 10. Remove inventory -> 200, second delete -> 404, list -> empty
        HttpResponse<String> delResp = send("DELETE", "/api/pharmacy/inventory/" + medId, pharm1Token, null);
        assertEquals(200, delResp.statusCode());
        assertTrue(JsonParser.parseString(delResp.body()).getAsJsonObject().get("deleted").getAsBoolean());
        assertEquals(404, send("DELETE", "/api/pharmacy/inventory/" + medId, pharm1Token, null).statusCode());

        HttpResponse<String> afterDelList = send("GET", "/api/pharmacy/inventory", pharm1Token, null);
        assertEquals(200, afterDelList.statusCode());
        assertEquals(0, JsonParser.parseString(afterDelList.body()).getAsJsonArray().size());
        assertFalse(afterDelList.body().contains(medName));
    }

    private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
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
