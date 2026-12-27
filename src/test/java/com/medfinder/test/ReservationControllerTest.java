package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.medfinder.controller.ReservationController;
import com.medfinder.model.Customer;
import com.medfinder.model.Medicine;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import com.medfinder.model.User;
import com.medfinder.repository.CustomerRepository;
import com.medfinder.repository.InventoryRepository;
import com.medfinder.repository.MedicineRepository;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.repository.UserRepository;
import com.medfinder.security.TokenService;
import com.medfinder.service.ReservationService;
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

class ReservationControllerTest {

    private HttpServer server;
    private int port;
    private HttpClient client;
    private TokenService tokenService;

    private final List<Integer> reservationIds = new ArrayList<>();
    private final List<Integer> pharmacyIds = new ArrayList<>();
    private final List<Integer> medicineIds = new ArrayList<>();
    private final List<Integer> userIds = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        TestDatabaseSupport.requireIsolatedTestDatabase();
        tokenService = new TokenService(TestDatabaseSupport.TEST_SECRET, 3600);
        ReservationController controller = new ReservationController(
                new ReservationService(), new PharmacyRepository(), tokenService);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/reservations", controller);
        server.start();
        port = server.getAddress().getPort();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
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
    void fullReservationAuthorizationAndWorkflowTest() throws Exception {
        String runId = "junit_rc_" + System.currentTimeMillis();
        UserRepository userRepo = new UserRepository();
        CustomerRepository customerRepo = new CustomerRepository();
        PharmacyRepository pharmacyRepo = new PharmacyRepository();
        MedicineRepository medicineRepo = new MedicineRepository();
        InventoryRepository inventoryRepo = new InventoryRepository();

        // 2 customers, 2 pharmacies, 2 medicines
        Customer cust1 = customerRepo.createCustomer(
                "jrc1_" + runId, "jrc1_" + runId + "@example.com", "Pass@123", "+251911000021", "Bole");
        userIds.add(cust1.getUserId());
        Customer cust2 = customerRepo.createCustomer(
                "jrc2_" + runId, "jrc2_" + runId + "@example.com", "Pass@123", "+251911000022", "Piazza");
        userIds.add(cust2.getUserId());

        Pharmacy pharm1 = pharmacyRepo.createPharmacy(
                "jrp1_" + runId, "jrp1_" + runId + "@example.com", "Pass@123",
                "RC Pharm 1", "Bole", "+251110000021", "p1_" + runId + "@p.com", "08:00-22:00");
        pharmacyIds.add(pharm1.getPharmacyId());
        User p1Owner = userRepo.findByUsername("jrp1_" + runId);
        if (p1Owner != null) userIds.add(p1Owner.getUserId());

        Pharmacy pharm2 = pharmacyRepo.createPharmacy(
                "jrp2_" + runId, "jrp2_" + runId + "@example.com", "Pass@123",
                "RC Pharm 2", "Piazza", "+251110000022", "p2_" + runId + "@p.com", "09:00-21:00");
        pharmacyIds.add(pharm2.getPharmacyId());
        User p2Owner = userRepo.findByUsername("jrp2_" + runId);
        if (p2Owner != null) userIds.add(p2Owner.getUserId());

        Medicine med1 = medicineRepo.createMedicine("JRCMed1_" + runId, "Tabs", "Painkiller", "Julphar");
        medicineIds.add(med1.getMedicineId());
        Medicine med2 = medicineRepo.createMedicine("JRCMed2_" + runId, "Caps", "Antibiotic", "Cadila");
        medicineIds.add(med2.getMedicineId());

        inventoryRepo.addInventory(pharm1.getPharmacyId(), med1.getMedicineId(), 25.00, 10);
        inventoryRepo.addInventory(pharm1.getPharmacyId(), med2.getMedicineId(), 40.00, 5);

        String cust1Token = tokenService.generateToken(cust1.getUserId(), "CUSTOMER");
        String cust2Token = tokenService.generateToken(cust2.getUserId(), "CUSTOMER");
        String pharm1Token = tokenService.generateToken(p1Owner.getUserId(), "PHARMACY");
        String pharm2Token = tokenService.generateToken(p2Owner.getUserId(), "PHARMACY");

        // Missing, tampered, expired tokens -> 401
        assertEquals(401, send("GET", "/api/reservations/customer", null, null).statusCode());
        assertEquals(401, send("GET", "/api/reservations/customer",
                cust1Token.substring(0, cust1Token.length() - 2) + "AA", null).statusCode());
        TokenService expSvc = new TokenService(TestDatabaseSupport.TEST_SECRET, 1);
        String expToken = expSvc.generateToken(cust1.getUserId(), "CUSTOMER");
        Thread.sleep(1100);
        assertEquals(401, send("GET", "/api/reservations/customer", expToken, null).statusCode());

        // Customer 1 creates reservation (201), Pharmacy blocked from creating (403)
        String body1 = String.format("{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":4}]}",
                pharm1.getPharmacyId(), med1.getMedicineId());
        HttpResponse<String> rCreate = send("POST", "/api/reservations", cust1Token, body1);
        assertEquals(201, rCreate.statusCode());
        assertFalse(rCreate.body().contains("password"));
        int res1Id = JsonParser.parseString(rCreate.body()).getAsJsonObject().get("reservationId").getAsInt();
        reservationIds.add(res1Id);

        assertEquals(403, send("POST", "/api/reservations", pharm1Token, body1).statusCode());

        // Listing & detail isolation across 2 customers and 2 pharmacies
        assertEquals(1, JsonParser.parseString(
                send("GET", "/api/reservations/customer", cust1Token, null).body()).getAsJsonArray().size());
        assertEquals(0, JsonParser.parseString(
                send("GET", "/api/reservations/customer", cust2Token, null).body()).getAsJsonArray().size());
        assertEquals(1, JsonParser.parseString(
                send("GET", "/api/reservations/pharmacy?status=PENDING", pharm1Token, null).body()).getAsJsonArray().size());
        assertEquals(0, JsonParser.parseString(
                send("GET", "/api/reservations/pharmacy", pharm2Token, null).body()).getAsJsonArray().size());

        assertEquals(200, send("GET", "/api/reservations/" + res1Id, cust1Token, null).statusCode());
        assertEquals(403, send("GET", "/api/reservations/" + res1Id, cust2Token, null).statusCode());
        assertEquals(200, send("GET", "/api/reservations/" + res1Id, pharm1Token, null).statusCode());
        assertEquals(403, send("GET", "/api/reservations/" + res1Id, pharm2Token, null).statusCode());
        assertEquals(400, send("GET", "/api/reservations/invalid", cust1Token, null).statusCode());
        assertEquals(404, send("GET", "/api/reservations/999999", cust1Token, null).statusCode());

        // Role & cross-tenant blocks on actions
        assertEquals(403, send("PATCH", "/api/reservations/" + res1Id + "/approve", cust1Token, null).statusCode());
        assertEquals(403, send("PATCH", "/api/reservations/" + res1Id + "/reject", cust1Token, null).statusCode());
        assertEquals(403, send("PATCH", "/api/reservations/" + res1Id + "/approve", pharm2Token, null).statusCode());
        assertEquals(403, send("PATCH", "/api/reservations/" + res1Id + "/cancel", pharm1Token, null).statusCode());
        assertEquals(403, send("PATCH", "/api/reservations/" + res1Id + "/cancel", cust2Token, null).statusCode());

        // Approve -> 200, stock drops 10 -> 6, then invalid transitions -> 409
        HttpResponse<String> rApprove = send("PATCH", "/api/reservations/" + res1Id + "/approve", pharm1Token, null);
        assertEquals(200, rApprove.statusCode());
        JsonObject approvedObj = JsonParser.parseString(rApprove.body()).getAsJsonObject();
        assertEquals("APPROVED", approvedObj.get("status").getAsString());
        assertEquals(6, inventoryRepo.findInventoryItem(pharm1.getPharmacyId(), med1.getMedicineId()).getQuantityAvailable());
        assertEquals(409, send("PATCH", "/api/reservations/" + res1Id + "/cancel", cust1Token, null).statusCode());
        assertEquals(409, send("PATCH", "/api/reservations/" + res1Id + "/reject", pharm1Token, null).statusCode());

        // Over-stock -> 409, then reject -> 200
        String overBody = String.format("{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":50}]}",
                pharm1.getPharmacyId(), med1.getMedicineId());
        int resOverId = JsonParser.parseString(send("POST", "/api/reservations", cust1Token, overBody).body())
                .getAsJsonObject().get("reservationId").getAsInt();
        reservationIds.add(resOverId);
        assertEquals(409, send("PATCH", "/api/reservations/" + resOverId + "/approve", pharm1Token, null).statusCode());
        assertEquals(200, send("PATCH", "/api/reservations/" + resOverId + "/reject", pharm1Token, null).statusCode());

        // Cancel pending -> 200
        String cancelBody = String.format("{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":1}]}",
                pharm1.getPharmacyId(), med2.getMedicineId());
        int resCancelId = JsonParser.parseString(send("POST", "/api/reservations", cust1Token, cancelBody).body())
                .getAsJsonObject().get("reservationId").getAsInt();
        reservationIds.add(resCancelId);
        assertEquals(200, send("PATCH", "/api/reservations/" + resCancelId + "/cancel", cust1Token, null).statusCode());

        // Duplicate medicine IDs merge cleanly
        String dupMergeBody = String.format(
                "{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":1},{\"medicineId\":%d,\"quantity\":2}]}",
                pharm1.getPharmacyId(), med1.getMedicineId(), med1.getMedicineId());
        HttpResponse<String> rDupMerge = send("POST", "/api/reservations", cust1Token, dupMergeBody);
        assertEquals(201, rDupMerge.statusCode());
        JsonObject dupObj = JsonParser.parseString(rDupMerge.body()).getAsJsonObject();
        reservationIds.add(dupObj.get("reservationId").getAsInt());
        assertEquals(1, dupObj.getAsJsonArray("items").size());
        assertEquals(3, dupObj.getAsJsonArray("items").get(0).getAsJsonObject().get("quantity").getAsInt());

        // Invalid reservation requests -> 400 (and no DB records created)
        int beforeCount = JsonParser.parseString(
                send("GET", "/api/reservations/customer", cust1Token, null).body()).getAsJsonArray().size();
        assertEquals(400, send("POST", "/api/reservations", cust1Token,
                String.format("{\"pharmacyId\":%d,\"items\":[]}", pharm1.getPharmacyId())).statusCode());
        assertEquals(400, send("POST", "/api/reservations", cust1Token,
                String.format("{\"pharmacyId\":%d}", pharm1.getPharmacyId())).statusCode());
        assertEquals(400, send("POST", "/api/reservations", cust1Token,
                String.format("{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":0}]}",
                        pharm1.getPharmacyId(), med1.getMedicineId())).statusCode());
        assertEquals(400, send("POST", "/api/reservations", cust1Token,
                String.format("{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":-5}]}",
                        pharm1.getPharmacyId(), med1.getMedicineId())).statusCode());
        assertEquals(400, send("POST", "/api/reservations", cust1Token,
                String.format("{\"pharmacyId\":%d,\"items\":[{\"medicineId\":%d,\"quantity\":2147483647},{\"medicineId\":%d,\"quantity\":1}]}",
                        pharm1.getPharmacyId(), med1.getMedicineId(), med1.getMedicineId())).statusCode());
        int afterCount = JsonParser.parseString(
                send("GET", "/api/reservations/customer", cust1Token, null).body()).getAsJsonArray().size();
        assertEquals(beforeCount, afterCount);
    }

    @Test
    void reservationItemCountBoundaryAndOverflowUnitTest() throws Exception {
        // Use a local stubbed ReservationService to test 50-item boundary and overflow without DB writes
        ReservationService stubService = new ReservationService() {
            @Override
            public Reservation createReservation(int customerId, int pharmacyId, List<ReservationItem> items) {
                if (items == null || items.isEmpty()) {
                    throw new IllegalArgumentException("Reservation must include at least one item.");
                }
                if (items.size() > MAX_RESERVATION_ITEMS) {
                    throw new IllegalArgumentException("Reservation cannot contain more than " + MAX_RESERVATION_ITEMS + " items.");
                }
                for (ReservationItem item : items) {
                    if (item.getMedicineId() <= 0 || item.getQuantity() <= 0) {
                        throw new IllegalArgumentException("Invalid item.");
                    }
                }
                Reservation r = new Reservation(customerId, pharmacyId);
                r.setReservationId(1);
                r.addItem(new ReservationItem(1, 1, 10.0));
                return r;
            }
        };
        ReservationController stubController = new ReservationController(
                stubService, new PharmacyRepository(), tokenService);
        HttpServer localServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        localServer.createContext("/api/reservations", stubController);
        localServer.start();
        try {
            int localPort = localServer.getAddress().getPort();
            String token = tokenService.generateToken(1, "CUSTOMER");

            // 50 distinct items -> 201
            String fiftyItems = buildItemsJson(50);
            HttpResponse<String> ok50 = sendToPort(localPort, "POST", "/api/reservations", token,
                    "{\"pharmacyId\":1,\"items\":" + fiftyItems + "}");
            assertEquals(201, ok50.statusCode());

            // 51 distinct items -> 400
            String fiftyOneItems = buildItemsJson(51);
            HttpResponse<String> bad51 = sendToPort(localPort, "POST", "/api/reservations", token,
                    "{\"pharmacyId\":1,\"items\":" + fiftyOneItems + "}");
            assertEquals(400, bad51.statusCode());

            // Real ReservationService rejects quantity overflow before touching DB
            ReservationService realService = new ReservationService();
            IllegalArgumentException overflowEx = org.junit.jupiter.api.Assertions.assertThrows(
                    IllegalArgumentException.class,
                    () -> realService.createReservation(1, 1, List.of(
                            new ReservationItem(1, Integer.MAX_VALUE, 0.0),
                            new ReservationItem(1, 1, 0.0))));
            org.junit.jupiter.api.Assertions.assertTrue(
                    overflowEx.getMessage().contains("Combined reservation quantity exceeds the allowed limit"));
        } finally {
            localServer.stop(0);
        }
    }

    private String buildItemsJson(int count) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 1; i <= count; i++) {
            if (i > 1) sb.append(',');
            sb.append("{\"medicineId\":").append(i).append(",\"quantity\":1}");
        }
        return sb.append(']').toString();
    }

    private HttpResponse<String> sendToPort(int targetPort, String method, String path,
                                            String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + targetPort + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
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
