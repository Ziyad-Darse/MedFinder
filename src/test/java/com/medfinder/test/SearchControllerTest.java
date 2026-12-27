package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.medfinder.controller.SearchController;
import com.medfinder.model.Medicine;
import com.medfinder.model.MedicineSearchResult;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.User;
import com.medfinder.repository.InventoryRepository;
import com.medfinder.repository.MedicineRepository;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.repository.UserRepository;
import com.medfinder.service.SearchService;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;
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

class SearchControllerTest {

    private HttpServer server;
    private int port;
    private HttpClient client;

    private final List<Integer> pharmacyIds = new ArrayList<>();
    private final List<Integer> medicineIds = new ArrayList<>();
    private final List<Integer> userIds = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        TestDatabaseSupport.requireIsolatedTestDatabase();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/medicines", new SearchController(new SearchService()));
        server.start();
        port = server.getAddress().getPort();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        if (!pharmacyIds.isEmpty() || !medicineIds.isEmpty() || !userIds.isEmpty()) {
            TestDatabaseSupport.cleanupAndVerify(List.of(), pharmacyIds, medicineIds, userIds);
            pharmacyIds.clear();
            medicineIds.clear();
            userIds.clear();
        }
    }

    @Test
    void searchCompareAndValidationEndpoints() throws Exception {
        String runId = "junit_sc_" + System.currentTimeMillis();
        UserRepository userRepo = new UserRepository();
        PharmacyRepository pharmacyRepo = new PharmacyRepository();
        MedicineRepository medicineRepo = new MedicineRepository();
        InventoryRepository inventoryRepo = new InventoryRepository();

        Pharmacy p1 = pharmacyRepo.createPharmacy(
                "jsc1_" + runId, "jsc1_" + runId + "@example.com", "Pass@123",
                "Bole Care " + runId, "12 Bole Road", "+251110000001", "b_" + runId + "@p.com", "08:00-22:00");
        pharmacyIds.add(p1.getPharmacyId());
        User u1 = userRepo.findByUsername("jsc1_" + runId);
        if (u1 != null) userIds.add(u1.getUserId());

        Pharmacy p2 = pharmacyRepo.createPharmacy(
                "jsc2_" + runId, "jsc2_" + runId + "@example.com", "Pass@123",
                "Piazza Care " + runId, "45 Piazza Ave", "+251110000002", "p_" + runId + "@p.com", "09:00-21:00");
        pharmacyIds.add(p2.getPharmacyId());
        User u2 = userRepo.findByUsername("jsc2_" + runId);
        if (u2 != null) userIds.add(u2.getUserId());

        String exactName = "JPara " + runId;
        String catName = "JPain_" + runId;
        Medicine mExact = medicineRepo.createMedicine(exactName, "500mg", catName, "Julphar");
        medicineIds.add(mExact.getMedicineId());
        Medicine mZero = medicineRepo.createMedicine("JPara Syrup " + runId, "Syrup", catName, "Epharm");
        medicineIds.add(mZero.getMedicineId());

        inventoryRepo.addInventory(p1.getPharmacyId(), mExact.getMedicineId(), 35.75, 25);
        inventoryRepo.addInventory(p2.getPharmacyId(), mExact.getMedicineId(), 28.25, 10);
        inventoryRepo.addInventory(p1.getPharmacyId(), mZero.getMedicineId(), 15.00, 0);

        String encodedExact = URLEncoder.encode(exactName, StandardCharsets.UTF_8);
        String encodedCat = URLEncoder.encode(catName, StandardCharsets.UTF_8);

        // Search by name (public, includes 0-stock, no private userId/password)
        HttpResponse<String> rSearch = get("/api/medicines/search?name=jpara%20");
        assertEquals(200, rSearch.statusCode());
        assertEquals(3, JsonParser.parseString(rSearch.body()).getAsJsonArray().size());
        assertFalse(rSearch.body().contains("\"userId\""));
        assertFalse(rSearch.body().contains("password"));

        // Search by category
        HttpResponse<String> rCat = get("/api/medicines/category?category=" + encodedCat.toLowerCase());
        assertEquals(200, rCat.statusCode());
        assertEquals(3, JsonParser.parseString(rCat.body()).getAsJsonArray().size());

        // Available only
        HttpResponse<String> rAvail = get("/api/medicines/available?name=jpara");
        assertEquals(200, rAvail.statusCode());
        assertEquals(2, JsonParser.parseString(rAvail.body()).getAsJsonArray().size());

        // Compare prices (ascending BigDecimal)
        HttpResponse<String> rCmp = get("/api/medicines/compare?name=%20" + encodedExact + "%20");
        assertEquals(200, rCmp.statusCode());
        JsonArray cmpArr = JsonParser.parseString(rCmp.body()).getAsJsonArray();
        assertEquals(2, cmpArr.size());
        assertEquals(0, new BigDecimal("28.25").compareTo(cmpArr.get(0).getAsJsonObject().get("price").getAsBigDecimal()));
        assertEquals(0, new BigDecimal("35.75").compareTo(cmpArr.get(1).getAsJsonObject().get("price").getAsBigDecimal()));

        // Address filter (backward compatibility)
        HttpResponse<String> rNearby = get("/api/medicines/nearby?name=jpara&address=Bole%20Road");
        assertEquals(200, rNearby.statusCode());
        assertEquals(1, JsonParser.parseString(rNearby.body()).getAsJsonArray().size());

        // Null pharmacy coordinates on newly created pharmacies are safely excluded from coordinate nearby search
        HttpResponse<String> rNullCoordsNearby = get("/api/medicines/nearby?name=" + encodedExact + "&lat=8.99&lon=38.78");
        assertEquals(200, rNullCoordsNearby.statusCode());
        assertEquals(0, JsonParser.parseString(rNullCoordsNearby.body()).getAsJsonArray().size());

        // Coordinate nearby search against imported prototype data returns distanceKm, coordinates, and flags
        HttpResponse<String> rProtoNearby = get("/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm=15");
        assertEquals(200, rProtoNearby.statusCode());
        JsonArray protoArr = JsonParser.parseString(rProtoNearby.body()).getAsJsonArray();
        assertTrue(protoArr.size() > 0);
        double prevDist = -1.0;
        for (int i = 0; i < protoArr.size(); i++) {
            JsonObject obj = protoArr.get(i).getAsJsonObject();
            assertTrue(obj.has("latitude") && !obj.get("latitude").isJsonNull());
            assertTrue(obj.has("longitude") && !obj.get("longitude").isJsonNull());
            assertTrue(obj.has("distanceKm") && !obj.get("distanceKm").isJsonNull());
            assertTrue(obj.get("isPrototype").getAsBoolean());
            assertTrue(obj.get("isEstimated").getAsBoolean());
            double dist = obj.get("distanceKm").getAsDouble();
            assertTrue(dist >= 0.0 && dist <= 15.0);
            assertTrue(dist >= prevDist);
            prevDist = dist;
        }

        // Empty results -> 200 []
        HttpResponse<String> rEmpty = get("/api/medicines/search?name=DoesNotExist_" + runId);
        assertEquals(200, rEmpty.statusCode());
        assertEquals("[]", rEmpty.body());

        // Missing/blank params, malformed encoding, unsupported method
        assertEquals(400, get("/api/medicines/search").statusCode());
        assertEquals(400, get("/api/medicines/search?name=%20").statusCode());
        assertTrue(sendRawGet("/api/medicines/search?name=%ZZ").startsWith("HTTP/1.1 400"));

        // Boundary length validation: max allowed -> 200 [], over max -> 400
        assertEquals(200, get("/api/medicines/search?name=" + "m".repeat(100)).statusCode());
        assertEquals(400, get("/api/medicines/search?name=" + "m".repeat(101)).statusCode());
        assertEquals(400, get("/api/medicines/available?name=" + "m".repeat(101)).statusCode());
        assertEquals(400, get("/api/medicines/compare?name=" + "m".repeat(101)).statusCode());
        assertEquals(200, get("/api/medicines/category?category=" + "c".repeat(100)).statusCode());
        assertEquals(400, get("/api/medicines/category?category=" + "c".repeat(101)).statusCode());
        assertEquals(200, get("/api/medicines/nearby?name=para&address=" + "a".repeat(255)).statusCode());
        assertEquals(400, get("/api/medicines/nearby?name=para&address=" + "a".repeat(256)).statusCode());

        HttpRequest postReq = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + "/api/medicines/search?name=para"))
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        assertEquals(405, client.send(postReq, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void nearbyCoordinateSortingValidationAndFlags() throws Exception {
        // 1. Haversine calculation check (~0.795 km between two Bole/Kirkos points)
        double haversine = InventoryRepository.calculateHaversineDistanceKm(8.99262, 38.7814, 8.99388, 38.77428);
        assertEquals(0.795, haversine, 0.05);

        // 2. Deterministic ordering (distance asc, then price asc), radius filter, null coords, flags
        SearchService stubService = new SearchService() {
            @Override
            public ArrayList<MedicineSearchResult> searchAvailableNearby(
                    String medicineName, double latitude, double longitude, Double radiusKm) {
                ArrayList<MedicineSearchResult> raw = new ArrayList<>();
                // Farther pharmacy (2.5 km)
                raw.add(new MedicineSearchResult(1, "Amoxicillin 250 mg", "Capsules", "Antibiotic", "Proto",
                        10, "Far Pharmacy", "Yeka", "+251110000010", new BigDecimal("50.00"), 10,
                        9.0150, 38.7814, null, true, true));
                // Nearer pharmacy A (same coords as user -> 0 km, higher price)
                raw.add(new MedicineSearchResult(1, "Amoxicillin 250 mg", "Capsules", "Antibiotic", "Proto",
                        11, "Near Expensive", "Bole", "+251110000011", new BigDecimal("120.00"), 5,
                        8.9900, 38.7800, null, false, false));
                // Nearer pharmacy B (same coords as user -> 0 km, lower price)
                raw.add(new MedicineSearchResult(1, "Amoxicillin 250 mg", "Capsules", "Antibiotic", "Proto",
                        12, "Near Cheap", "Bole", "+251110000012", new BigDecimal("95.00"), 8,
                        8.9900, 38.7800, null, true, true));
                // Pharmacy with null coordinates (must be skipped safely)
                raw.add(new MedicineSearchResult(1, "Amoxicillin 250 mg", "Capsules", "Antibiotic", "Proto",
                        13, "No Coords", "Arada", "+251110000013", new BigDecimal("40.00"), 8,
                        null, null, null, false, false));

                ArrayList<MedicineSearchResult> out = new ArrayList<>();
                for (MedicineSearchResult r : raw) {
                    if (r.getLatitude() == null || r.getLongitude() == null) {
                        continue;
                    }
                    double dist = InventoryRepository.calculateHaversineDistanceKm(
                            latitude, longitude, r.getLatitude(), r.getLongitude());
                    if (radiusKm != null && dist > radiusKm) {
                        continue;
                    }
                    out.add(new MedicineSearchResult(
                            r.getMedicineId(), r.getMedicineName(), r.getDescription(), r.getCategory(),
                            r.getManufacturer(), r.getPharmacyId(), r.getPharmacyName(), r.getPharmacyAddress(),
                            r.getPharmacyPhone(), r.getPrice(), r.getAvailableQuantity(),
                            r.getLatitude(), r.getLongitude(), Math.round(dist * 1000.0) / 1000.0,
                            r.isPrototype(), r.isEstimated()));
                }
                out.sort(java.util.Comparator
                        .comparingDouble((MedicineSearchResult r) -> r.getDistanceKm())
                        .thenComparing(MedicineSearchResult::getPrice));
                return out;
            }
        };

        HttpServer localServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        localServer.createContext("/api/medicines", new SearchController(stubService));
        localServer.start();
        int localPort = localServer.getAddress().getPort();
        try {
            HttpResponse<String> ok = client.send(HttpRequest.newBuilder()
                    .uri(URI.create("http://127.0.0.1:" + localPort
                            + "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm=2.0"))
                    .GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, ok.statusCode());
            JsonArray arr = JsonParser.parseString(ok.body()).getAsJsonArray();
            assertEquals(2, arr.size());
            // Secondary sort by price at equal distance
            assertEquals("Near Cheap", arr.get(0).getAsJsonObject().get("pharmacyName").getAsString());
            assertTrue(arr.get(0).getAsJsonObject().get("isPrototype").getAsBoolean());
            assertTrue(arr.get(0).getAsJsonObject().get("isEstimated").getAsBoolean());
            assertEquals("Near Expensive", arr.get(1).getAsJsonObject().get("pharmacyName").getAsString());
            assertFalse(arr.get(1).getAsJsonObject().get("isPrototype").getAsBoolean());
            assertFalse(arr.get(1).getAsJsonObject().get("isEstimated").getAsBoolean());

            // Validation errors -> 400
            String[] invalidQueries = {
                "/api/medicines/nearby?name=Amoxicillin&lat=91&lon=38.78",
                "/api/medicines/nearby?name=Amoxicillin&lat=-91&lon=38.78",
                "/api/medicines/nearby?name=Amoxicillin&lat=abc&lon=38.78",
                "/api/medicines/nearby?name=Amoxicillin&lon=38.78",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=181",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=-181",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=xyz",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm=0",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm=-5",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm=bad",
                "/api/medicines/nearby?name=Amoxicillin&lat=8.99&lon=38.78&radiusKm="
            };
            for (String q : invalidQueries) {
                HttpResponse<String> err = client.send(HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + localPort + q))
                        .GET().build(), HttpResponse.BodyHandlers.ofString());
                assertEquals(400, err.statusCode(), "Expected 400 for " + q);
            }
        } finally {
            localServer.stop(0);
        }
    }

    private HttpResponse<String> get(String pathAndQuery) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + pathAndQuery))
                .GET().build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private String sendRawGet(String rawPathAndQuery) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            OutputStream out = socket.getOutputStream();
            String req = "GET " + rawPathAndQuery + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n";
            out.write(req.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
