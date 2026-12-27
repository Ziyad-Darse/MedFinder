package com.medfinder.controller;

import com.medfinder.api.HttpHelper;
import com.medfinder.dto.CreateReservationRequest;
import com.medfinder.dto.ReservationItemRequest;
import com.medfinder.dto.ReservationResponse;
import com.medfinder.exception.ApiException;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import com.medfinder.model.ReservationStatus;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.security.AuthContext;
import com.medfinder.security.TokenService;
import com.medfinder.service.ReservationService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ReservationController implements HttpHandler {

    private static final String BASE_PATH = "/api/reservations";
    private static final String PATH_CUSTOMER = "/api/reservations/customer";
    private static final String PATH_PHARMACY = "/api/reservations/pharmacy";

    private final ReservationService reservationService;
    private final PharmacyRepository pharmacyRepository;
    private final TokenService tokenService;

    public ReservationController() {
        this(new ReservationService(), new PharmacyRepository(), new TokenService());
    }

    public ReservationController(ReservationService reservationService,
                                 PharmacyRepository pharmacyRepository,
                                 TokenService tokenService) {
        if (reservationService == null) {
            throw new IllegalArgumentException("ReservationService cannot be null.");
        }
        if (pharmacyRepository == null) {
            throw new IllegalArgumentException("PharmacyRepository cannot be null.");
        }
        if (tokenService == null) {
            throw new IllegalArgumentException("TokenService cannot be null.");
        }
        this.reservationService = reservationService;
        this.pharmacyRepository = pharmacyRepository;
        this.tokenService = tokenService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if ("OPTIONS".equalsIgnoreCase(method)) {
                HttpHelper.sendEmpty(exchange, 204);
                return;
            }

            // Every endpoint requires a valid Bearer token
            String token = HttpHelper.extractBearerToken(exchange);
            AuthContext auth = tokenService.verifyToken(token);

            String path = exchange.getRequestURI().getPath();
            if (BASE_PATH.equals(path)) {
                if (!"POST".equalsIgnoreCase(method)) {
                    throw new ApiException(405, "Method not allowed. Use POST.");
                }
                handleCreateReservation(exchange, auth);
                return;
            }

            if (PATH_CUSTOMER.equals(path)) {
                if (!"GET".equalsIgnoreCase(method)) {
                    throw new ApiException(405, "Method not allowed. Use GET.");
                }
                handleGetCustomerReservations(exchange, auth);
                return;
            }

            if (PATH_PHARMACY.equals(path)) {
                if (!"GET".equalsIgnoreCase(method)) {
                    throw new ApiException(405, "Method not allowed. Use GET.");
                }
                handleGetPharmacyReservations(exchange, auth);
                return;
            }

            if (path != null && path.startsWith(BASE_PATH + "/")) {
                String remainder = path.substring((BASE_PATH + "/").length());
                String[] segments = remainder.split("/");
                if (segments.length == 1 && !segments[0].isEmpty()) {
                    if (!"GET".equalsIgnoreCase(method)) {
                        throw new ApiException(405, "Method not allowed. Use GET.");
                    }
                    int reservationId = parsePositiveId(segments[0], "reservation ID");
                    handleGetReservationById(exchange, auth, reservationId);
                    return;
                }
                if (segments.length == 2 && !segments[0].isEmpty()) {
                    if (!"PATCH".equalsIgnoreCase(method)) {
                        throw new ApiException(405, "Method not allowed. Use PATCH.");
                    }
                    int reservationId = parsePositiveId(segments[0], "reservation ID");
                    String action = segments[1];
                    if ("approve".equals(action)) {
                        handleApproveReservation(exchange, auth, reservationId);
                        return;
                    }
                    if ("reject".equals(action)) {
                        handleRejectReservation(exchange, auth, reservationId);
                        return;
                    }
                    if ("cancel".equals(action)) {
                        handleCancelReservation(exchange, auth, reservationId);
                        return;
                    }
                }
            }

            throw new ApiException(404, "Endpoint not found.");
        } catch (Exception e) {
            HttpHelper.handleException(exchange, e);
        }
    }

    private void handleCreateReservation(HttpExchange exchange, AuthContext auth)
            throws IOException, SQLException {
        requireRole(auth, "CUSTOMER");

        CreateReservationRequest req = HttpHelper.readJsonBody(exchange, CreateReservationRequest.class);
        if (req.getPharmacyId() <= 0) {
            throw new ApiException(400, "Pharmacy ID must be positive.");
        }
        List<ReservationItemRequest> reqItems = req.getItems();
        if (reqItems == null || reqItems.isEmpty()) {
            throw new ApiException(400, "Reservation must include at least one item.");
        }
        if (reqItems.size() > ReservationService.MAX_RESERVATION_ITEMS) {
            throw new ApiException(400,
                    "Reservation cannot contain more than " + ReservationService.MAX_RESERVATION_ITEMS + " items.");
        }

        List<ReservationItem> items = new ArrayList<>(reqItems.size());
        for (ReservationItemRequest itemReq : reqItems) {
            if (itemReq == null || itemReq.getMedicineId() <= 0 || itemReq.getQuantity() <= 0) {
                throw new ApiException(400, "Each item must have positive medicineId and quantity.");
            }
            items.add(new ReservationItem(itemReq.getMedicineId(), itemReq.getQuantity(), 0.0));
        }

        try {
            Reservation created = reservationService.createReservation(
                    auth.getUserId(), req.getPharmacyId(), items);
            HttpHelper.sendJson(exchange, 201, ReservationResponse.fromReservation(created));
        } catch (IllegalArgumentException e) {
            String msg = (e.getMessage() == null) ? "Invalid reservation request." : e.getMessage();
            if (msg.toLowerCase().contains("pharmacy not found")) {
                throw new ApiException(404, msg);
            }
            throw new ApiException(400, msg);
        }
    }

    private void handleGetCustomerReservations(HttpExchange exchange, AuthContext auth)
            throws IOException, SQLException {
        requireRole(auth, "CUSTOMER");
        ArrayList<Reservation> reservations = reservationService.getCustomerReservations(auth.getUserId());
        HttpHelper.sendJson(exchange, 200, toResponseList(reservations));
    }

    private void handleGetPharmacyReservations(HttpExchange exchange, AuthContext auth)
            throws IOException, SQLException {
        requireRole(auth, "PHARMACY");
        Pharmacy pharmacy = resolveOwnedPharmacy(auth.getUserId());

        Map<String, String> queryParams = parseQueryParams(exchange.getRequestURI().getRawQuery());
        String statusParam = queryParams.get("status");
        ReservationStatus statusFilter = null;
        if (statusParam != null) {
            try {
                statusFilter = ReservationStatus.valueOf(statusParam.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new ApiException(400,
                        "Invalid reservation status filter. Allowed values: PENDING, APPROVED, REJECTED, CANCELLED.");
            }
        }

        ArrayList<Reservation> reservations = reservationService.getPharmacyReservations(
                pharmacy.getPharmacyId(), statusFilter);
        HttpHelper.sendJson(exchange, 200, toResponseList(reservations));
    }

    private void handleGetReservationById(HttpExchange exchange, AuthContext auth, int reservationId)
            throws IOException, SQLException {
        Reservation reservation = reservationService.getReservationById(reservationId);
        if (reservation == null) {
            throw new ApiException(404, "Reservation not found.");
        }

        if ("CUSTOMER".equals(auth.getRole())) {
            if (reservation.getCustomerId() != auth.getUserId()) {
                throw new ApiException(403, "Access denied.");
            }
        } else if ("PHARMACY".equals(auth.getRole())) {
            Pharmacy pharmacy = resolveOwnedPharmacy(auth.getUserId());
            if (reservation.getPharmacyId() != pharmacy.getPharmacyId()) {
                throw new ApiException(403, "Access denied.");
            }
        } else {
            throw new ApiException(403, "Access denied.");
        }

        HttpHelper.sendJson(exchange, 200, ReservationResponse.fromReservation(reservation));
    }

    private void handleApproveReservation(HttpExchange exchange, AuthContext auth, int reservationId)
            throws IOException, SQLException {
        requireRole(auth, "PHARMACY");
        Pharmacy pharmacy = resolveOwnedPharmacy(auth.getUserId());

        boolean approved;
        try {
            approved = reservationService.approveReservation(reservationId, pharmacy.getPharmacyId());
        } catch (IllegalArgumentException e) {
            throw new ApiException(403, "Access denied.");
        }

        if (!approved) {
            Reservation existing = reservationService.getReservationById(reservationId);
            if (existing == null) {
                throw new ApiException(404, "Reservation not found.");
            }
            throw new ApiException(409, "Reservation cannot be approved due to insufficient stock or invalid status.");
        }

        Reservation updated = reservationService.getReservationById(reservationId);
        HttpHelper.sendJson(exchange, 200, ReservationResponse.fromReservation(updated));
    }

    private void handleRejectReservation(HttpExchange exchange, AuthContext auth, int reservationId)
            throws IOException, SQLException {
        requireRole(auth, "PHARMACY");
        Pharmacy pharmacy = resolveOwnedPharmacy(auth.getUserId());

        boolean rejected;
        try {
            rejected = reservationService.rejectReservation(reservationId, pharmacy.getPharmacyId());
        } catch (IllegalArgumentException e) {
            throw new ApiException(403, "Access denied.");
        }

        if (!rejected) {
            Reservation existing = reservationService.getReservationById(reservationId);
            if (existing == null) {
                throw new ApiException(404, "Reservation not found.");
            }
            throw new ApiException(409, "Only pending reservations can be rejected.");
        }

        Reservation updated = reservationService.getReservationById(reservationId);
        HttpHelper.sendJson(exchange, 200, ReservationResponse.fromReservation(updated));
    }

    private void handleCancelReservation(HttpExchange exchange, AuthContext auth, int reservationId)
            throws IOException, SQLException {
        requireRole(auth, "CUSTOMER");

        boolean cancelled;
        try {
            cancelled = reservationService.cancelReservation(reservationId, auth.getUserId());
        } catch (IllegalArgumentException e) {
            throw new ApiException(403, "Access denied.");
        }

        if (!cancelled) {
            Reservation existing = reservationService.getReservationById(reservationId);
            if (existing == null) {
                throw new ApiException(404, "Reservation not found.");
            }
            throw new ApiException(409, "Only pending reservations can be cancelled.");
        }

        Reservation updated = reservationService.getReservationById(reservationId);
        HttpHelper.sendJson(exchange, 200, ReservationResponse.fromReservation(updated));
    }

    private void requireRole(AuthContext auth, String expectedRole) {
        if (!expectedRole.equals(auth.getRole())) {
            throw new ApiException(403, "Access denied for role: " + auth.getRole());
        }
    }

    private Pharmacy resolveOwnedPharmacy(int ownerUserId) throws SQLException {
        Pharmacy pharmacy = pharmacyRepository.findByOwnerUserId(ownerUserId);
        if (pharmacy == null) {
            throw new ApiException(403, "No pharmacy profile associated with this account.");
        }
        return pharmacy;
    }

    private int parsePositiveId(String raw, String label) {
        try {
            int id = Integer.parseInt(raw);
            if (id <= 0) {
                throw new ApiException(400, "Invalid " + label + ".");
            }
            return id;
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Invalid " + label + ".");
        }
    }

    private ArrayList<ReservationResponse> toResponseList(ArrayList<Reservation> reservations) {
        ArrayList<ReservationResponse> list = new ArrayList<>(reservations.size());
        for (Reservation res : reservations) {
            list.add(ReservationResponse.fromReservation(res));
        }
        return list;
    }

    private Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> params = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String rawKey = (eq >= 0) ? pair.substring(0, eq) : pair;
            String rawVal = (eq >= 0) ? pair.substring(eq + 1) : "";
            try {
                params.put(URLDecoder.decode(rawKey, StandardCharsets.UTF_8),
                        URLDecoder.decode(rawVal, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                throw new ApiException(400, "Malformed URL encoding in query parameters.");
            }
        }
        return params;
    }
}
