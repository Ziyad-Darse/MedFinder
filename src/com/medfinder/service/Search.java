package com.medfinder.service;

import com.medfinder.model.Medicine;
import com.medfinder.model.Pharmacy;
import java.util.ArrayList;

public class Search {

    // Attributes
    private String searchKeyword;
    private ArrayList<Medicine> searchResults;
    private ArrayList<Pharmacy> matchedPharmacies;
    private ArrayList<Medicine> matchedMedicines;

    // Constructor
    public Search() {
        this.searchKeyword = "";
        this.searchResults = new ArrayList<>();
        this.matchedPharmacies = new ArrayList<>();
        this.matchedMedicines = new ArrayList<>();
    }

    // Getters
    public String getSearchKeyword() {
        return searchKeyword;
    }

    public ArrayList<Medicine> getSearchResults() {
        return new ArrayList<>(searchResults);
    }

    public ArrayList<Pharmacy> getMatchedPharmacies() {
        return new ArrayList<>(matchedPharmacies);
    }

    public ArrayList<Medicine> getMatchedMedicines() {
        return new ArrayList<>(matchedMedicines);
    }

    // ==================== Flat Medicine List Searches (Preserved) ====================

    // Search medicine by name
    public ArrayList<Medicine> searchMedicineByName(
            String name, ArrayList<Medicine> medicines) {

        clearSearchResults();
        searchKeyword = (name == null) ? "" : name.trim();

        if (searchKeyword.isEmpty() || medicines == null) {
            return getSearchResults();
        }

        String query = searchKeyword.toLowerCase();
        for (Medicine medicine : medicines) {
            if (medicine != null &&
                medicine.getMedicineName() != null &&
                medicine.getMedicineName().toLowerCase().contains(query)) {

                searchResults.add(medicine);
            }
        }

        return getSearchResults();
    }

    // Search medicine by category
    public ArrayList<Medicine> searchByCategory(
            String category, ArrayList<Medicine> medicines) {

        clearSearchResults();
        searchKeyword = (category == null) ? "" : category.trim();

        if (searchKeyword.isEmpty() || medicines == null) {
            return getSearchResults();
        }

        for (Medicine medicine : medicines) {
            if (medicine != null &&
                medicine.getCategory() != null &&
                medicine.getCategory().equalsIgnoreCase(searchKeyword)) {

                searchResults.add(medicine);
            }
        }

        return getSearchResults();
    }

    // ==================== Pharmacy-Wide Searches ====================

    // Search medicine by name across multiple pharmacies (all stock levels)
    public ArrayList<Medicine> searchAcrossPharmaciesByName(
            String name, ArrayList<Pharmacy> pharmacies) {
        return searchAcrossPharmaciesByName(name, pharmacies, false);
    }

    // Search medicine by name across multiple pharmacies with optional in-stock filter
    public ArrayList<Medicine> searchAcrossPharmaciesByName(
            String name, ArrayList<Pharmacy> pharmacies, boolean inStockOnly) {
        return searchAcrossPharmacies(name, pharmacies, inStockOnly, false, false);
    }

    // Search medicine by category across multiple pharmacies (all stock levels)
    public ArrayList<Medicine> searchAcrossPharmaciesByCategory(
            String category, ArrayList<Pharmacy> pharmacies) {
        return searchAcrossPharmaciesByCategory(category, pharmacies, false);
    }

    // Search medicine by category across multiple pharmacies with optional in-stock filter
    public ArrayList<Medicine> searchAcrossPharmaciesByCategory(
            String category, ArrayList<Pharmacy> pharmacies, boolean inStockOnly) {
        return searchAcrossPharmacies(category, pharmacies, inStockOnly, true, false);
    }

    // Compare prices for an exact-match, in-stock medicine across pharmacies (lowest to highest)
    public ArrayList<Medicine> comparePricesAcrossPharmacies(
            String medicineName, ArrayList<Pharmacy> pharmacies) {

        searchAcrossPharmacies(medicineName, pharmacies, true, false, true);

        if (matchedMedicines.isEmpty()) {
            System.out.println("No pharmacy currently has \"" + searchKeyword + "\" in stock.");
            return getMatchedMedicines();
        }

        System.out.println("\n===== PRICE COMPARISON FOR: " + searchKeyword.toUpperCase() + " =====");
        displayPharmacySearchResults();
        return getMatchedMedicines();
    }

    // Shared helper for pharmacy-wide name/category search, filtering, and price sorting
    private ArrayList<Medicine> searchAcrossPharmacies(
            String queryInput, ArrayList<Pharmacy> pharmacies,
            boolean inStockOnly, boolean byCategory, boolean exactNameMatch) {

        clearSearchResults();
        searchKeyword = (queryInput == null) ? "" : queryInput.trim();

        if (searchKeyword.isEmpty() || pharmacies == null || pharmacies.isEmpty()) {
            return getMatchedMedicines();
        }

        String lowerQuery = searchKeyword.toLowerCase();

        for (Pharmacy pharmacy : pharmacies) {
            if (pharmacy == null) {
                continue;
            }
            ArrayList<Medicine> inventory = pharmacy.getMedicines();
            if (inventory == null) {
                continue;
            }

            for (Medicine medicine : inventory) {
                if (medicine == null) {
                    continue;
                }
                if (inStockOnly && !medicine.isAvailable()) {
                    continue;
                }

                boolean matches;
                if (byCategory) {
                    matches = medicine.getCategory() != null
                            && medicine.getCategory().equalsIgnoreCase(searchKeyword);
                } else if (exactNameMatch) {
                    matches = medicine.getMedicineName() != null
                            && medicine.getMedicineName().trim().equalsIgnoreCase(searchKeyword);
                } else {
                    matches = medicine.getMedicineName() != null
                            && medicine.getMedicineName().toLowerCase().contains(lowerQuery);
                }

                if (matches) {
                    matchedPharmacies.add(pharmacy);
                    matchedMedicines.add(medicine);
                }
            }
        }

        sortMatchedResultsByPrice();
        searchResults.addAll(matchedMedicines);

        return getMatchedMedicines();
    }

    // Sort both parallel lists together by medicine price (lowest to highest)
    private void sortMatchedResultsByPrice() {
        int n = matchedMedicines.size();
        for (int i = 0; i < n - 1; i++) {
            int minIndex = i;
            for (int j = i + 1; j < n; j++) {
                if (matchedMedicines.get(j).getPrice() < matchedMedicines.get(minIndex).getPrice()) {
                    minIndex = j;
                }
            }
            if (minIndex != i) {
                Medicine tempMed = matchedMedicines.get(i);
                matchedMedicines.set(i, matchedMedicines.get(minIndex));
                matchedMedicines.set(minIndex, tempMed);

                Pharmacy tempPharmacy = matchedPharmacies.get(i);
                matchedPharmacies.set(i, matchedPharmacies.get(minIndex));
                matchedPharmacies.set(minIndex, tempPharmacy);
            }
        }
    }

    // ==================== Display & Reset ====================

    // Display flat search results
    public void displaySearchResults() {

        if (searchResults.isEmpty()) {
            System.out.println("No medicines found.");
            return;
        }

        System.out.println("\n===== MEDICINE SEARCH RESULTS =====");

        for (Medicine medicine : searchResults) {
            medicine.displayMedicineInfo();
            System.out.println("----------------------------------");
        }

        System.out.println("Total results: " + searchResults.size());
    }

    // Display pharmacy-wide search results with pharmacy details and pricing
    public void displayPharmacySearchResults() {

        if (matchedMedicines.isEmpty() || matchedPharmacies.size() != matchedMedicines.size()) {
            System.out.println("No matching medicines found across pharmacies.");
            return;
        }

        System.out.println("\n===== PHARMACY MEDICINE SEARCH RESULTS =====");

        for (int i = 0; i < matchedMedicines.size(); i++) {
            Pharmacy pharmacy = matchedPharmacies.get(i);
            Medicine medicine = matchedMedicines.get(i);

            System.out.println("Pharmacy: " + pharmacy.getPharmacyName());
            System.out.println("Address: " + pharmacy.getAddress());
            System.out.println("Phone: " + pharmacy.getPhoneNumber());
            System.out.println("Medicine: " + medicine.getMedicineName());
            System.out.println("Price: " + medicine.getPrice());
            System.out.println("Available Quantity: " + medicine.getQuantityAvailable());
            System.out.println("----------------------------------");
        }

        System.out.println("Total results: " + matchedMedicines.size());
    }

    // Clear previous search results
    public void clearSearchResults() {
        searchResults.clear();
        matchedPharmacies.clear();
        matchedMedicines.clear();
        searchKeyword = "";
    }
}
