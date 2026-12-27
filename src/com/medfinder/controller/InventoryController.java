package com.medfinder.controller;

import com.medfinder.api.HttpHelper;
import com.medfinder.dto.AddInventoryRequest;
import com.medfinder.dto.CreateMedicineRequest;
import com.medfinder.dto.InventoryItemDto;
import com.medfinder.dto.MedicineDto;
import com.medfinder.dto.UpdatePriceRequest;
import com.medfinder.dto.UpdateStockRequest;
import com.medfinder.exception.ApiException;
import com.medfinder.model.Medicine;
import com.medfinder.model.Pharmacy;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.security.AuthContext;
import com.medfinder.security.TokenService;
import com.medfinder.service.InventoryService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class InventoryController implements HttpHandler {

    private static final String PATH_CATALOG = "/api/medicines/catalog";
    private static final String PATH_INVENTORY = "/api/pharmacy/inventory";
    private static final int MAX_CATALOG_QUERY_LENGTH = 100;

    private final InventoryService inventoryService;
    private final PharmacyRepository pharmacyRepository;
    private final TokenService tokenService;

    public InventoryController() {
        this(new InventoryService(), new PharmacyRepository(), new TokenService());
    }

    public InventoryController(InventoryService inventoryService,
                               PharmacyRepository pharmacyRepository,
                               TokenService tokenService) {
        if (inventoryService == null) {
            throw new IllegalArgumentException("InventoryService cannot be null.");
        }
        if (pharmacyRepository == null) {
            throw new IllegalArgumentException("PharmacyRepository cannot be null.");
        }
        if (tokenService == null) {
            throw new IllegalArgumentException("TokenService cannot be null.");
        }
        this.inventoryService = inventoryService;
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

            String path = exchange.getRequestURI().getPath();
            if (PATH_CATALOG.equals(path)) {
                handleCatalogRoute(exchange, method);
                return;
            }

            if (PATH_INVENTORY.equals(path) || (path != null && path.startsWith(PATH_INVENTORY + "/"))) {
                handleInventoryRoute(exchange, method, path);
                return;
            }

            throw new ApiException(404, "Endpoint not found.");
        } catch (Exception e) {
            HttpHelper.handleException(exchange, e);
        }
    }

    private void handleCatalogRoute(HttpExchange exchange, String method) throws IOException, SQLException {
        if ("GET".equalsIgnoreCase(method)) {
            Map<String, String> params = parseQueryParams(exchange.getRequestURI().getRawQuery());
            String name = requireParam(params, "name", MAX_CATALOG_QUERY_LENGTH);
            ArrayList<Medicine> matches = inventoryService.searchCatalogByName(name);
            ArrayList<MedicineDto> dtos = new ArrayList<>(matches.size());
            for (Medicine m : matches) {
                dtos.add(MedicineDto.fromModel(m));
            }
            HttpHelper.sendJson(exchange, 200, dtos);
            return;
        }

        if ("POST".equalsIgnoreCase(method)) {
            AuthContext auth = authenticatePharmacy(exchange);
            // Verify pharmacy profile exists for this PHARMACY user
            resolveOwnedPharmacy(auth.getUserId());

            CreateMedicineRequest req = HttpHelper.readJsonBody(exchange, CreateMedicineRequest.class);
            try {
                Medicine created = inventoryService.createCatalogMedicine(
                        req.getMedicineName(), req.getDescription(), req.getCategory(), req.getManufacturer());
                HttpHelper.sendJson(exchange, 201, MedicineDto.fromModel(created));
            } catch (IllegalArgumentException e) {
                throw new ApiException(400, safeMessage(e, "Invalid medicine catalog request."));
            }
            return;
        }

        throw new ApiException(405, "Method not allowed. Use GET or POST.");
    }

    private void handleInventoryRoute(HttpExchange exchange, String method, String path)
            throws IOException, SQLException {
        AuthContext auth = authenticatePharmacy(exchange);
        Pharmacy pharmacy = resolveOwnedPharmacy(auth.getUserId());
        int pharmacyId = pharmacy.getPharmacyId();

        if (PATH_INVENTORY.equals(path)) {
            if ("GET".equalsIgnoreCase(method)) {
                ArrayList<Medicine> items = inventoryService.listPharmacyInventory(pharmacyId);
                ArrayList<InventoryItemDto> dtos = new ArrayList<>(items.size());
                for (Medicine m : items) {
                    dtos.add(InventoryItemDto.fromHydratedMedicine(pharmacyId, m));
                }
                HttpHelper.sendJson(exchange, 200, dtos);
                return;
            }

            if ("POST".equalsIgnoreCase(method)) {
                AddInventoryRequest req = HttpHelper.readJsonBody(exchange, AddInventoryRequest.class);
                try {
                    Medicine added = inventoryService.addInventoryItem(
                            pharmacyId, req.getMedicineId(), req.getPrice(), req.getQuantityAvailable());
                    HttpHelper.sendJson(exchange, 201, InventoryItemDto.fromHydratedMedicine(pharmacyId, added));
                } catch (IllegalArgumentException e) {
                    throw mapInventoryException(e);
                }
                return;
            }

            throw new ApiException(405, "Method not allowed. Use GET or POST.");
        }

        String remainder = path.substring((PATH_INVENTORY + "/").length());
        String[] segments = remainder.split("/");

        if (segments.length == 1 && !segments[0].isEmpty()) {
            if (!"DELETE".equalsIgnoreCase(method)) {
                throw new ApiException(405, "Method not allowed. Use DELETE.");
            }
            int medicineId = parsePositiveId(segments[0], "medicine ID");
            boolean removed = inventoryService.removeInventoryItem(pharmacyId, medicineId);
            if (!removed) {
                throw new ApiException(404, "Inventory item not found for this pharmacy.");
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("deleted", true);
            result.put("pharmacyId", pharmacyId);
            result.put("medicineId", medicineId);
            HttpHelper.sendJson(exchange, 200, result);
            return;
        }

        if (segments.length == 2 && !segments[0].isEmpty()) {
            int medicineId = parsePositiveId(segments[0], "medicine ID");
            String action = segments[1];

            if ("price".equals(action)) {
                if (!"PATCH".equalsIgnoreCase(method)) {
                    throw new ApiException(405, "Method not allowed. Use PATCH.");
                }
                UpdatePriceRequest req = HttpHelper.readJsonBody(exchange, UpdatePriceRequest.class);
                try {
                    Medicine updated = inventoryService.updateInventoryPrice(pharmacyId, medicineId, req.getPrice());
                    if (updated == null) {
                        throw new ApiException(404, "Inventory item not found for this pharmacy.");
                    }
                    HttpHelper.sendJson(exchange, 200, InventoryItemDto.fromHydratedMedicine(pharmacyId, updated));
                } catch (IllegalArgumentException e) {
                    throw new ApiException(400, safeMessage(e, "Invalid price update request."));
                }
                return;
            }

            if ("stock".equals(action)) {
                if (!"PATCH".equalsIgnoreCase(method)) {
                    throw new ApiException(405, "Method not allowed. Use PATCH.");
                }
                UpdateStockRequest req = HttpHelper.readJsonBody(exchange, UpdateStockRequest.class);
                try {
                    Medicine updated = inventoryService.updateInventoryStock(
                            pharmacyId, medicineId, req.getQuantityAvailable());
                    if (updated == null) {
                        throw new ApiException(404, "Inventory item not found for this pharmacy.");
                    }
                    HttpHelper.sendJson(exchange, 200, InventoryItemDto.fromHydratedMedicine(pharmacyId, updated));
                } catch (IllegalArgumentException e) {
                    throw new ApiException(400, safeMessage(e, "Invalid stock update request."));
                }
                return;
            }
        }

        throw new ApiException(404, "Endpoint not found.");
    }

    private AuthContext authenticatePharmacy(HttpExchange exchange) {
        String token = HttpHelper.extractBearerToken(exchange);
        AuthContext auth = tokenService.verifyToken(token);
        if (!"PHARMACY".equals(auth.getRole())) {
            throw new ApiException(403, "Access denied for role: " + auth.getRole());
        }
        return auth;
    }

    private Pharmacy resolveOwnedPharmacy(int ownerUserId) throws SQLException {
        Pharmacy pharmacy = pharmacyRepository.findByOwnerUserId(ownerUserId);
        if (pharmacy == null) {
            throw new ApiException(403, "No pharmacy profile associated with this account.");
        }
        return pharmacy;
    }

    private ApiException mapInventoryException(IllegalArgumentException e) {
        String msg = safeMessage(e, "Invalid inventory request.");
        String lower = msg.toLowerCase();
        if (lower.contains("already exists")) {
            return new ApiException(409, msg);
        }
        if (lower.contains("not found")) {
            return new ApiException(404, msg);
        }
        return new ApiException(400, msg);
    }

    private String safeMessage(IllegalArgumentException e, String fallback) {
        return (e.getMessage() == null || e.getMessage().trim().isEmpty()) ? fallback : e.getMessage();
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

    private String requireParam(Map<String, String> params, String name, int maxLength) {
        String value = params.get(name);
        if (value == null || value.trim().isEmpty()) {
            throw new ApiException(400, "Missing or blank query parameter: " + name);
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ApiException(400,
                    "Query parameter '" + name + "' must not exceed " + maxLength + " characters.");
        }
        return trimmed;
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
