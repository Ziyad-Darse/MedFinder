package com.medfinder.repository;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.model.Medicine;
import com.medfinder.model.MedicineSearchResult;
import com.medfinder.model.Pharmacy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

public class InventoryRepository {

    private static final String DUPLICATE_KEY_SQL_STATE = "23505";
    private static final String FK_VIOLATION_SQL_STATE = "23503";

    /**
     * Adds a medicine to a pharmacy's inventory with pharmacy-specific price and stock.
     */
    public boolean addInventory(int pharmacyId, int medicineId, double price,
                                int quantityAvailable) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return addInventory(conn, pharmacyId, medicineId, price, quantityAvailable);
        }
    }

    public boolean addInventory(Connection conn, int pharmacyId, int medicineId,
                                double price, int quantityAvailable) throws SQLException {
        validateIds(pharmacyId, medicineId);
        BigDecimal validPrice = toMoney(price);
        if (quantityAvailable < 0) {
            throw new IllegalArgumentException("Quantity available cannot be negative.");
        }

        String sql = "INSERT INTO inventory (pharmacy_id, medicine_id, price, quantity_available, updated_at) "
                + "VALUES (?, ?, ?, ?, NOW())";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, pharmacyId);
            ps.setInt(2, medicineId);
            ps.setBigDecimal(3, validPrice);
            ps.setInt(4, quantityAvailable);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            if (DUPLICATE_KEY_SQL_STATE.equals(e.getSQLState())) {
                throw new IllegalArgumentException(
                        "Medicine ID " + medicineId + " already exists in pharmacy ID " + pharmacyId + " inventory.");
            }
            if (FK_VIOLATION_SQL_STATE.equals(e.getSQLState())) {
                throw new IllegalArgumentException("Invalid pharmacy ID or medicine ID.");
            }
            throw e;
        }
    }

    /**
     * Finds a single medicine in a pharmacy's inventory, hydrated with that pharmacy's price and stock.
     */
    public Medicine findInventoryItem(int pharmacyId, int medicineId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findInventoryItem(conn, pharmacyId, medicineId);
        }
    }

    public Medicine findInventoryItem(Connection conn, int pharmacyId, int medicineId) throws SQLException {
        if (pharmacyId <= 0 || medicineId <= 0) {
            return null;
        }
        String sql = "SELECT m.medicine_id, m.medicine_name, m.description, m.category, m.manufacturer, "
                + "i.price, i.quantity_available "
                + "FROM inventory i "
                + "JOIN medicines m ON i.medicine_id = m.medicine_id "
                + "WHERE i.pharmacy_id = ? AND i.medicine_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, pharmacyId);
            ps.setInt(2, medicineId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapHydratedMedicine(rs) : null;
            }
        }
    }

    /**
     * Lists all medicines in a pharmacy's inventory, hydrated with that pharmacy's price and stock.
     */
    public ArrayList<Medicine> listInventoryForPharmacy(int pharmacyId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return listInventoryForPharmacy(conn, pharmacyId);
        }
    }

    public ArrayList<Medicine> listInventoryForPharmacy(Connection conn, int pharmacyId) throws SQLException {
        ArrayList<Medicine> items = new ArrayList<>();
        if (pharmacyId <= 0) {
            return items;
        }
        String sql = "SELECT m.medicine_id, m.medicine_name, m.description, m.category, m.manufacturer, "
                + "i.price, i.quantity_available "
                + "FROM inventory i "
                + "JOIN medicines m ON i.medicine_id = m.medicine_id "
                + "WHERE i.pharmacy_id = ? "
                + "ORDER BY m.medicine_name ASC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, pharmacyId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(mapHydratedMedicine(rs));
                }
            }
        }
        return items;
    }

    /**
     * Updates a medicine's price in a specific pharmacy's inventory.
     */
    public boolean updatePrice(int pharmacyId, int medicineId, double newPrice) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return updatePrice(conn, pharmacyId, medicineId, newPrice);
        }
    }

    public boolean updatePrice(Connection conn, int pharmacyId, int medicineId, double newPrice) throws SQLException {
        validateIds(pharmacyId, medicineId);
        BigDecimal validPrice = toMoney(newPrice);

        String sql = "UPDATE inventory SET price = ?, updated_at = NOW() "
                + "WHERE pharmacy_id = ? AND medicine_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, validPrice);
            ps.setInt(2, pharmacyId);
            ps.setInt(3, medicineId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Sets the available quantity for a medicine in a specific pharmacy's inventory.
     */
    public boolean updateQuantity(int pharmacyId, int medicineId, int newQuantity) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return updateQuantity(conn, pharmacyId, medicineId, newQuantity);
        }
    }

    public boolean updateQuantity(Connection conn, int pharmacyId, int medicineId, int newQuantity) throws SQLException {
        validateIds(pharmacyId, medicineId);
        if (newQuantity < 0) {
            throw new IllegalArgumentException("Quantity available cannot be negative.");
        }

        String sql = "UPDATE inventory SET quantity_available = ?, updated_at = NOW() "
                + "WHERE pharmacy_id = ? AND medicine_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, newQuantity);
            ps.setInt(2, pharmacyId);
            ps.setInt(3, medicineId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Adds stock to an existing inventory entry.
     */
    public boolean restock(int pharmacyId, int medicineId, int amount) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return restock(conn, pharmacyId, medicineId, amount);
        }
    }

    public boolean restock(Connection conn, int pharmacyId, int medicineId, int amount) throws SQLException {
        validateIds(pharmacyId, medicineId);
        if (amount <= 0) {
            throw new IllegalArgumentException("Restock amount must be greater than 0.");
        }

        String sql = "UPDATE inventory SET quantity_available = quantity_available + ?, updated_at = NOW() "
                + "WHERE pharmacy_id = ? AND medicine_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, amount);
            ps.setInt(2, pharmacyId);
            ps.setInt(3, medicineId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Removes an inventory entry for a pharmacy.
     */
    public boolean removeInventory(int pharmacyId, int medicineId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return removeInventory(conn, pharmacyId, medicineId);
        }
    }

    public boolean removeInventory(Connection conn, int pharmacyId, int medicineId) throws SQLException {
        if (pharmacyId <= 0 || medicineId <= 0) {
            return false;
        }
        String sql = "DELETE FROM inventory WHERE pharmacy_id = ? AND medicine_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, pharmacyId);
            ps.setInt(2, medicineId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Searches available (in-stock) inventory across all pharmacies, sorted from lowest to highest price.
     * Populates outPharmacies (if non-null) in index sync with the returned hydrated Medicine list.
     */
    public ArrayList<Medicine> searchAvailableAcrossPharmacies(
            String medicineNameQuery, boolean exactNameMatch,
            ArrayList<Pharmacy> outPharmacies) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return searchAvailableAcrossPharmacies(conn, medicineNameQuery, exactNameMatch, outPharmacies);
        }
    }

    public ArrayList<Medicine> searchAvailableAcrossPharmacies(
            Connection conn, String medicineNameQuery, boolean exactNameMatch,
            ArrayList<Pharmacy> outPharmacies) throws SQLException {

        ArrayList<Medicine> matchedMedicines = new ArrayList<>();
        if (outPharmacies != null) {
            outPharmacies.clear();
        }
        if (medicineNameQuery == null || medicineNameQuery.trim().isEmpty()) {
            return matchedMedicines;
        }

        String trimmed = medicineNameQuery.trim();
        String namePredicate = exactNameMatch
                ? "LOWER(TRIM(m.medicine_name)) = LOWER(?)"
                : "LOWER(m.medicine_name) LIKE LOWER(?)";

        String sql = "SELECT p.pharmacy_id, p.pharmacy_name, p.address, p.phone_number, p.email, p.opening_hours, "
                + "m.medicine_id, m.medicine_name, m.description, m.category, m.manufacturer, "
                + "i.price, i.quantity_available "
                + "FROM inventory i "
                + "JOIN medicines m ON i.medicine_id = m.medicine_id "
                + "JOIN pharmacies p ON i.pharmacy_id = p.pharmacy_id "
                + "WHERE i.quantity_available > 0 AND " + namePredicate + " "
                + "ORDER BY i.price ASC, p.pharmacy_name ASC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, exactNameMatch ? trimmed : "%" + trimmed + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (outPharmacies != null) {
                        outPharmacies.add(new Pharmacy(
                                rs.getInt("pharmacy_id"),
                                rs.getString("pharmacy_name"),
                                rs.getString("address"),
                                rs.getString("phone_number"),
                                rs.getString("email"),
                                rs.getString("opening_hours")
                        ));
                    }
                    matchedMedicines.add(mapHydratedMedicine(rs));
                }
            }
        }
        return matchedMedicines;
    }

    // ==================== MedicineSearchResult Queries ====================

    public ArrayList<MedicineSearchResult> searchResultsByName(String medicineName) throws SQLException {
        if (medicineName == null || medicineName.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return executeSearchResults(
                "LOWER(m.medicine_name) LIKE LOWER(?)",
                "%" + medicineName.trim() + "%",
                null
        );
    }

    public ArrayList<MedicineSearchResult> searchResultsByCategory(String category) throws SQLException {
        if (category == null || category.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return executeSearchResults(
                "LOWER(m.category) = LOWER(?)",
                category.trim(),
                null
        );
    }

    public ArrayList<MedicineSearchResult> searchAvailableResultsByName(String medicineName) throws SQLException {
        if (medicineName == null || medicineName.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return executeSearchResults(
                "i.quantity_available > 0 AND LOWER(m.medicine_name) LIKE LOWER(?)",
                "%" + medicineName.trim() + "%",
                null
        );
    }

    public ArrayList<MedicineSearchResult> compareAvailablePrices(String medicineName) throws SQLException {
        if (medicineName == null || medicineName.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return executeSearchResults(
                "i.quantity_available > 0 AND LOWER(TRIM(m.medicine_name)) = LOWER(?)",
                medicineName.trim(),
                null
        );
    }

    public ArrayList<MedicineSearchResult> searchAvailableResultsByNameAndAddress(
            String medicineName, String addressKeyword) throws SQLException {
        if (medicineName == null || medicineName.trim().isEmpty()
                || addressKeyword == null || addressKeyword.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return executeSearchResults(
                "i.quantity_available > 0 AND LOWER(m.medicine_name) LIKE LOWER(?) AND LOWER(p.address) LIKE LOWER(?)",
                "%" + medicineName.trim() + "%",
                "%" + addressKeyword.trim() + "%"
        );
    }

    public ArrayList<MedicineSearchResult> searchAvailableResultsNearby(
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
        if (medicineName == null || medicineName.trim().isEmpty()) {
            return new ArrayList<>();
        }

        ArrayList<MedicineSearchResult> candidates = executeSearchResults(
                "i.quantity_available > 0 AND LOWER(m.medicine_name) LIKE LOWER(?) "
                        + "AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL",
                "%" + medicineName.trim() + "%",
                null
        );

        ArrayList<MedicineSearchResult> nearby = new ArrayList<>();
        for (MedicineSearchResult item : candidates) {
            if (item.getLatitude() == null || item.getLongitude() == null) {
                continue;
            }
            double distKm = calculateHaversineDistanceKm(
                    latitude, longitude, item.getLatitude(), item.getLongitude());
            if (radiusKm != null && distKm > radiusKm) {
                continue;
            }
            nearby.add(new MedicineSearchResult(
                    item.getMedicineId(),
                    item.getMedicineName(),
                    item.getDescription(),
                    item.getCategory(),
                    item.getManufacturer(),
                    item.getPharmacyId(),
                    item.getPharmacyName(),
                    item.getPharmacyAddress(),
                    item.getPharmacyPhone(),
                    item.getPrice(),
                    item.getAvailableQuantity(),
                    item.getLatitude(),
                    item.getLongitude(),
                    Math.round(distKm * 1000.0) / 1000.0,
                    item.isPrototype(),
                    item.isEstimated()
            ));
        }

        nearby.sort(java.util.Comparator
                .comparingDouble((MedicineSearchResult r) -> r.getDistanceKm() != null ? r.getDistanceKm() : Double.MAX_VALUE)
                .thenComparing(MedicineSearchResult::getPrice)
                .thenComparing(MedicineSearchResult::getPharmacyName, String.CASE_INSENSITIVE_ORDER));
        return nearby;
    }

    public static double calculateHaversineDistanceKm(double lat1, double lon1, double lat2, double lon2) {
        final double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return earthRadiusKm * c;
    }

    private ArrayList<MedicineSearchResult> executeSearchResults(
            String whereClause, String param1, String param2) throws SQLException {
        ArrayList<MedicineSearchResult> results = new ArrayList<>();
        String sql = "SELECT m.medicine_id, m.medicine_name, m.description, m.category, m.manufacturer, "
                + "p.pharmacy_id, p.pharmacy_name, p.address, p.phone_number, "
                + "p.latitude, p.longitude, p.is_prototype, "
                + "i.price, i.quantity_available, i.is_estimated "
                + "FROM inventory i "
                + "JOIN medicines m ON i.medicine_id = m.medicine_id "
                + "JOIN pharmacies p ON i.pharmacy_id = p.pharmacy_id "
                + "WHERE " + whereClause + " "
                + "ORDER BY i.price ASC, p.pharmacy_name ASC";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, param1);
            if (param2 != null) {
                ps.setString(2, param2);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal latBd = rs.getBigDecimal("latitude");
                    BigDecimal lonBd = rs.getBigDecimal("longitude");
                    Double lat = latBd != null ? latBd.doubleValue() : null;
                    Double lon = lonBd != null ? lonBd.doubleValue() : null;
                    results.add(new MedicineSearchResult(
                            rs.getInt("medicine_id"),
                            rs.getString("medicine_name"),
                            rs.getString("description"),
                            rs.getString("category"),
                            rs.getString("manufacturer"),
                            rs.getInt("pharmacy_id"),
                            rs.getString("pharmacy_name"),
                            rs.getString("address"),
                            rs.getString("phone_number"),
                            rs.getBigDecimal("price"),
                            rs.getInt("quantity_available"),
                            lat,
                            lon,
                            null,
                            rs.getBoolean("is_prototype"),
                            rs.getBoolean("is_estimated")
                    ));
                }
            }
        }
        return results;
    }

    private Medicine mapHydratedMedicine(ResultSet rs) throws SQLException {
        BigDecimal price = rs.getBigDecimal("price");
        return new Medicine(
                rs.getInt("medicine_id"),
                rs.getString("medicine_name"),
                rs.getString("description"),
                rs.getString("category"),
                rs.getString("manufacturer"),
                price.doubleValue(),
                rs.getInt("quantity_available")
        );
    }

    private BigDecimal toMoney(double price) {
        if (Double.isNaN(price) || Double.isInfinite(price) || price < 0) {
            throw new IllegalArgumentException("Price cannot be negative or non-finite.");
        }
        return BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP);
    }

    private void validateIds(int pharmacyId, int medicineId) {
        if (pharmacyId <= 0 || medicineId <= 0) {
            throw new IllegalArgumentException("Pharmacy ID and Medicine ID must be positive.");
        }
    }
}
