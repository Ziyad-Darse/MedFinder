package com.medfinder.controller;

import com.medfinder.api.HttpHelper;
import com.medfinder.dto.MedicineSearchResultDto;
import com.medfinder.exception.ApiException;
import com.medfinder.model.MedicineSearchResult;
import com.medfinder.service.SearchService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class SearchController implements HttpHandler {

    private static final String PATH_SEARCH = "/api/medicines/search";
    private static final String PATH_CATEGORY = "/api/medicines/category";
    private static final String PATH_AVAILABLE = "/api/medicines/available";
    private static final String PATH_COMPARE = "/api/medicines/compare";
    private static final String PATH_NEARBY = "/api/medicines/nearby";
    private static final int MAX_SEARCH_NAME_LENGTH = 100;
    private static final int MAX_CATEGORY_LENGTH = 100;
    private static final int MAX_ADDRESS_LENGTH = 255;

    private final SearchService searchService;

    public SearchController() {
        this(new SearchService());
    }

    public SearchController(SearchService searchService) {
        if (searchService == null) {
            throw new IllegalArgumentException("SearchService cannot be null.");
        }
        this.searchService = searchService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if ("OPTIONS".equalsIgnoreCase(method)) {
                HttpHelper.sendEmpty(exchange, 204);
                return;
            }
            if (!"GET".equalsIgnoreCase(method)) {
                throw new ApiException(405, "Method not allowed. Use GET.");
            }

            String path = exchange.getRequestURI().getPath();
            Map<String, String> queryParams = parseQueryParams(exchange.getRequestURI().getRawQuery());

            ArrayList<MedicineSearchResult> results;
            if (PATH_SEARCH.equals(path)) {
                String name = requireParam(queryParams, "name", MAX_SEARCH_NAME_LENGTH);
                results = searchService.searchByName(name);
            } else if (PATH_CATEGORY.equals(path)) {
                String category = requireParam(queryParams, "category", MAX_CATEGORY_LENGTH);
                results = searchService.searchByCategory(category);
            } else if (PATH_AVAILABLE.equals(path)) {
                String name = requireParam(queryParams, "name", MAX_SEARCH_NAME_LENGTH);
                results = searchService.searchAvailableMedicines(name);
            } else if (PATH_COMPARE.equals(path)) {
                String name = requireParam(queryParams, "name", MAX_SEARCH_NAME_LENGTH);
                results = searchService.comparePrices(name);
            } else if (PATH_NEARBY.equals(path)) {
                String name = requireParam(queryParams, "name", MAX_SEARCH_NAME_LENGTH);
                if (queryParams.containsKey("lat") || queryParams.containsKey("lon")) {
                    double lat = requireDoubleParam(queryParams, "lat", -90.0, 90.0);
                    double lon = requireDoubleParam(queryParams, "lon", -180.0, 180.0);
                    Double radiusKm = parseOptionalPositiveDoubleParam(queryParams, "radiusKm");
                    results = searchService.searchAvailableNearby(name, lat, lon, radiusKm);
                } else {
                    String address = requireParam(queryParams, "address", MAX_ADDRESS_LENGTH);
                    results = searchService.searchAvailableByNameAndAddress(name, address);
                }
            } else {
                throw new ApiException(404, "Endpoint not found.");
            }

            HttpHelper.sendJson(exchange, 200, toDtoList(results));
        } catch (Exception e) {
            HttpHelper.handleException(exchange, e);
        }
    }

    private ArrayList<MedicineSearchResultDto> toDtoList(ArrayList<MedicineSearchResult> results) {
        ArrayList<MedicineSearchResultDto> dtos = new ArrayList<>(results.size());
        for (MedicineSearchResult result : results) {
            dtos.add(MedicineSearchResultDto.fromModel(result));
        }
        return dtos;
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

    private double requireDoubleParam(Map<String, String> params, String name, double min, double max) {
        String value = params.get(name);
        if (value == null || value.trim().isEmpty()) {
            throw new ApiException(400, "Missing or blank query parameter: " + name);
        }
        try {
            double parsed = Double.parseDouble(value.trim());
            if (!Double.isFinite(parsed) || parsed < min || parsed > max) {
                throw new ApiException(400,
                        "Query parameter '" + name + "' must be between " + min + " and " + max + ".");
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Query parameter '" + name + "' must be a valid number.");
        }
    }

    private Double parseOptionalPositiveDoubleParam(Map<String, String> params, String name) {
        if (!params.containsKey(name)) {
            return null;
        }
        String value = params.get(name);
        if (value == null || value.trim().isEmpty()) {
            throw new ApiException(400, "Query parameter '" + name + "' cannot be blank.");
        }
        try {
            double parsed = Double.parseDouble(value.trim());
            if (!Double.isFinite(parsed) || parsed <= 0.0) {
                throw new ApiException(400, "Query parameter '" + name + "' must be a positive number.");
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Query parameter '" + name + "' must be a valid number.");
        }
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
                String key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
                String val = URLDecoder.decode(rawVal, StandardCharsets.UTF_8);
                params.put(key, val);
            } catch (IllegalArgumentException e) {
                throw new ApiException(400, "Malformed URL encoding in query parameters.");
            }
        }
        return params;
    }
}
