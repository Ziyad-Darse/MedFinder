package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.medfinder.controller.ReservationController;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationStatus;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.security.TokenService;
import com.medfinder.service.ReservationService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReservationControllerStatusFilterTest {

    private static final byte[] TEST_SECRET =
            "reservation-status-filter-test-secret".getBytes(StandardCharsets.UTF_8);

    private HttpServer server;
    private int port;
    private HttpClient client;
    private TokenService tokenService;
    private RecordingReservationService reservationService;

    @BeforeEach
    void setUp() throws Exception {
        tokenService = new TokenService(TEST_SECRET, 3600);
        reservationService = new RecordingReservationService();
        PharmacyRepository pharmacyRepository = new PharmacyRepository() {
            @Override
            public Pharmacy findByOwnerUserId(int ownerUserId) {
                return new Pharmacy(1, "Test Pharmacy", "Test Address",
                        "+10000000000", "test@example.com", "09:00-17:00");
            }
        };
        ReservationController controller = new ReservationController(
                reservationService, pharmacyRepository, tokenService);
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
    }

    @Test
    void optionalStatusFilterRejectsBlankAndUnknownValues() throws Exception {
        String token = tokenService.generateToken(1, "PHARMACY");

        assertEquals(200, send(token, "/api/reservations/pharmacy").statusCode());
        assertNull(reservationService.lastStatus);

        assertEquals(200, send(token, "/api/reservations/pharmacy?status=pending").statusCode());
        assertEquals(ReservationStatus.PENDING, reservationService.lastStatus);

        int callsBeforeInvalidFilters = reservationService.callCount;
        HttpResponse<String> blankStatus = send(token, "/api/reservations/pharmacy?status=");
        assertEquals(400, blankStatus.statusCode());
        assertEquals(true, blankStatus.body().contains("PENDING, APPROVED, REJECTED, CANCELLED"));
        assertEquals(400, send(token, "/api/reservations/pharmacy?status=%20%20").statusCode());
        HttpResponse<String> unknownStatus = send(token, "/api/reservations/pharmacy?status=UNKNOWN");
        assertEquals(400, unknownStatus.statusCode());
        assertEquals(true, unknownStatus.body().contains("PENDING, APPROVED, REJECTED, CANCELLED"));
        assertEquals(callsBeforeInvalidFilters, reservationService.callCount);
    }

    @Test
    void lowercaseStatusFilterUsesRootLocale() throws Exception {
        String token = tokenService.generateToken(1, "PHARMACY");
        Locale originalLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertEquals(200, send(token, "/api/reservations/pharmacy?status=pending").statusCode());
            assertEquals(ReservationStatus.PENDING, reservationService.lastStatus);
        } finally {
            Locale.setDefault(originalLocale);
        }
    }

    private HttpResponse<String> send(String token, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static class RecordingReservationService extends ReservationService {
        private ReservationStatus lastStatus;
        private int callCount;

        @Override
        public ArrayList<Reservation> getPharmacyReservations(int pharmacyId, ReservationStatus status) {
            lastStatus = status;
            callCount++;
            return new ArrayList<>();
        }
    }
}
