package com.medfinder.service;

import com.medfinder.model.MedicineSearchResult;
import com.medfinder.repository.InventoryRepository;
import java.sql.SQLException;
import java.util.ArrayList;

public class SearchService {

    private final InventoryRepository inventoryRepository;

    public SearchService() {
        this(new InventoryRepository());
    }

    public SearchService(InventoryRepository inventoryRepository) {
        if (inventoryRepository == null) {
            throw new IllegalArgumentException("InventoryRepository cannot be null.");
        }
        this.inventoryRepository = inventoryRepository;
    }

    /**
     * Searches all pharmacies by partial, case-insensitive medicine name (all stock levels).
     */
    public ArrayList<MedicineSearchResult> searchByName(String medicineName) throws SQLException {
        if (isBlank(medicineName)) {
            return new ArrayList<>();
        }
        return inventoryRepository.searchResultsByName(medicineName.trim());
    }

    /**
     * Searches all pharmacies by exact, case-insensitive category (all stock levels).
     */
    public ArrayList<MedicineSearchResult> searchByCategory(String category) throws SQLException {
        if (isBlank(category)) {
            return new ArrayList<>();
        }
        return inventoryRepository.searchResultsByCategory(category.trim());
    }

    /**
     * Searches all pharmacies by partial, case-insensitive medicine name (in-stock only).
     */
    public ArrayList<MedicineSearchResult> searchAvailableMedicines(String medicineName) throws SQLException {
        if (isBlank(medicineName)) {
            return new ArrayList<>();
        }
        return inventoryRepository.searchAvailableResultsByName(medicineName.trim());
    }

    /**
     * Compares prices for an exact medicine name across pharmacies with stock > 0,
     * sorted from lowest to highest price.
     */
    public ArrayList<MedicineSearchResult> comparePrices(String medicineName) throws SQLException {
        if (isBlank(medicineName)) {
            return new ArrayList<>();
        }
        return inventoryRepository.compareAvailablePrices(medicineName.trim());
    }

    /**
     * Searches in-stock medicines matching both medicine name and pharmacy address keyword.
     */
    public ArrayList<MedicineSearchResult> searchAvailableByNameAndAddress(
            String medicineName, String addressKeyword) throws SQLException {
        if (isBlank(medicineName) || isBlank(addressKeyword)) {
            return new ArrayList<>();
        }
        return inventoryRepository.searchAvailableResultsByNameAndAddress(
                medicineName.trim(), addressKeyword.trim());
    }

    /**
     * Searches in-stock medicines near the supplied coordinates, optionally filtered by radiusKm,
     * sorted by distance ascending then price ascending.
     */
    public ArrayList<MedicineSearchResult> searchAvailableNearby(
            String medicineName, double latitude, double longitude, Double radiusKm) throws SQLException {
        if (!Double.isFinite(latitude) || latitude < -90.0 || latitude > 90.0) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90.");
        }
        if (!Double.isFinite(longitude) || longitude < -180.0 || longitude > 180.0) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180.");
        }
        if (radiusKm != null && (!Double.isFinite(radiusKm) || radiusKm <= 0.0)) {
            throw new IllegalArgumentException("Radius must be a positive number.");
        }
        if (isBlank(medicineName)) {
            return new ArrayList<>();
        }
        return inventoryRepository.searchAvailableResultsNearby(
                medicineName.trim(), latitude, longitude, radiusKm);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
