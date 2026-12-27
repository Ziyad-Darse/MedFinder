package com.medfinder.repository;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.model.Medicine;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

public class MedicineRepository {

    private static final String FK_VIOLATION_SQL_STATE = "23503";

    /**
     * Creates a new medicine in the shared medicines catalog.
     * Note: Catalog entries have price=0.0 and quantityAvailable=0;
     * pharmacy-specific price and stock live in the inventory table.
     */
    public Medicine createMedicine(String medicineName, String description,
                                   String category, String manufacturer) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return createMedicine(conn, medicineName, description, category, manufacturer);
        }
    }

    public Medicine createMedicine(Connection conn, String medicineName, String description,
                                   String category, String manufacturer) throws SQLException {
        String validName = validateRequiredText(medicineName, "Medicine name");
        String validDesc = normalizeOptionalText(description);
        String validCat = normalizeOptionalText(category);
        String validMfg = normalizeOptionalText(manufacturer);

        String sql = "INSERT INTO medicines (medicine_name, description, category, manufacturer) "
                + "VALUES (?, ?, ?, ?) RETURNING medicine_id";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, validName);
            ps.setString(2, validDesc);
            ps.setString(3, validCat);
            ps.setString(4, validMfg);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Failed to create medicine record.");
                }
                int id = rs.getInt("medicine_id");
                return new Medicine(id, validName, validDesc, validCat, validMfg, 0.0, 0);
            }
        }
    }

    /**
     * Finds a shared catalog medicine by ID (price=0.0, quantityAvailable=0).
     */
    public Medicine findById(int medicineId) throws SQLException {
        if (medicineId <= 0) {
            return null;
        }
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findById(conn, medicineId);
        }
    }

    public Medicine findById(Connection conn, int medicineId) throws SQLException {
        if (medicineId <= 0) {
            return null;
        }
        String sql = "SELECT medicine_id, medicine_name, description, category, manufacturer "
                + "FROM medicines WHERE medicine_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, medicineId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapCatalogMedicine(rs) : null;
            }
        }
    }

    /**
     * Searches the shared catalog by partial, case-insensitive medicine name.
     */
    public ArrayList<Medicine> searchByName(String name) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return searchByName(conn, name);
        }
    }

    public ArrayList<Medicine> searchByName(Connection conn, String name) throws SQLException {
        ArrayList<Medicine> results = new ArrayList<>();
        if (name == null || name.trim().isEmpty()) {
            return results;
        }
        String sql = "SELECT medicine_id, medicine_name, description, category, manufacturer "
                + "FROM medicines WHERE LOWER(medicine_name) LIKE LOWER(?) "
                + "ORDER BY medicine_name ASC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, "%" + name.trim() + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapCatalogMedicine(rs));
                }
            }
        }
        return results;
    }

    /**
     * Searches the shared catalog by exact, case-insensitive category.
     */
    public ArrayList<Medicine> searchByCategory(String category) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return searchByCategory(conn, category);
        }
    }

    public ArrayList<Medicine> searchByCategory(Connection conn, String category) throws SQLException {
        ArrayList<Medicine> results = new ArrayList<>();
        if (category == null || category.trim().isEmpty()) {
            return results;
        }
        String sql = "SELECT medicine_id, medicine_name, description, category, manufacturer "
                + "FROM medicines WHERE LOWER(category) = LOWER(?) "
                + "ORDER BY medicine_name ASC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, category.trim());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapCatalogMedicine(rs));
                }
            }
        }
        return results;
    }

    /**
     * Updates shared catalog details for a medicine.
     */
    public boolean updateMedicine(int medicineId, String medicineName, String description,
                                  String category, String manufacturer) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return updateMedicine(conn, medicineId, medicineName, description, category, manufacturer);
        }
    }

    public boolean updateMedicine(Connection conn, int medicineId, String medicineName,
                                  String description, String category, String manufacturer) throws SQLException {
        if (medicineId <= 0) {
            return false;
        }
        String validName = validateRequiredText(medicineName, "Medicine name");
        String validDesc = normalizeOptionalText(description);
        String validCat = normalizeOptionalText(category);
        String validMfg = normalizeOptionalText(manufacturer);

        String sql = "UPDATE medicines "
                + "SET medicine_name = ?, description = ?, category = ?, manufacturer = ? "
                + "WHERE medicine_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, validName);
            ps.setString(2, validDesc);
            ps.setString(3, validCat);
            ps.setString(4, validMfg);
            ps.setInt(5, medicineId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Deletes a medicine from the shared catalog only if no inventory or reservation_items reference it.
     */
    public boolean deleteMedicine(int medicineId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return deleteMedicine(conn, medicineId);
        }
    }

    public boolean deleteMedicine(Connection conn, int medicineId) throws SQLException {
        if (medicineId <= 0) {
            return false;
        }
        String sql = "DELETE FROM medicines WHERE medicine_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, medicineId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            if (FK_VIOLATION_SQL_STATE.equals(e.getSQLState())) {
                throw new IllegalStateException(
                        "Cannot delete medicine ID " + medicineId
                        + " because it is referenced by pharmacy inventory or reservations.");
            }
            throw e;
        }
    }

    private Medicine mapCatalogMedicine(ResultSet rs) throws SQLException {
        return new Medicine(
                rs.getInt("medicine_id"),
                rs.getString("medicine_name"),
                rs.getString("description"),
                rs.getString("category"),
                rs.getString("manufacturer"),
                0.0,
                0
        );
    }

    private String validateRequiredText(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        }
        return value.trim();
    }

    private String normalizeOptionalText(String value) {
        return (value == null) ? "" : value.trim();
    }
}
