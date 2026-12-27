package com.medfinder.repository;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.User;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class PharmacyRepository {

    private final UserRepository userRepository;

    public PharmacyRepository() {
        this.userRepository = new UserRepository();
    }

    /**
     * Creates a pharmacy owner account (users) and pharmacy profile (pharmacies)
     * inside a single atomic JDBC transaction.
     */
    public Pharmacy createPharmacy(String username, String loginEmail, String rawPassword,
                                   String pharmacyName, String address, String phoneNumber,
                                   String contactEmail, String openingHours) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Pharmacy pharmacy = createPharmacy(conn, username, loginEmail, rawPassword,
                        pharmacyName, address, phoneNumber, contactEmail, openingHours);
                conn.commit();
                return pharmacy;
            } catch (SQLException | RuntimeException ex) {
                rollbackQuietly(conn);
                throw ex;
            } finally {
                restoreAutoCommitQuietly(conn);
            }
        }
    }

    /**
     * Transaction-friendly overload using a caller-managed Connection.
     */
    public Pharmacy createPharmacy(Connection conn, String username, String loginEmail, String rawPassword,
                                   String pharmacyName, String address, String phoneNumber,
                                   String contactEmail, String openingHours) throws SQLException {
        String validName = validateRequiredText(pharmacyName, "Pharmacy name");
        String validAddress = validateRequiredText(address, "Address");
        String validPhone = validateRequiredText(phoneNumber, "Phone number");
        String validContactEmail = validateEmail(contactEmail, "Contact email");
        String validHours = validateRequiredText(openingHours, "Opening hours");

        User owner = userRepository.createUser(conn, username, loginEmail, rawPassword, "PHARMACY");

        String sql = "INSERT INTO pharmacies "
                + "(user_id, role, pharmacy_name, address, phone_number, email, opening_hours) "
                + "VALUES (?, 'PHARMACY', ?, ?, ?, ?, ?) RETURNING pharmacy_id";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, owner.getUserId());
            ps.setString(2, validName);
            ps.setString(3, validAddress);
            ps.setString(4, validPhone);
            ps.setString(5, validContactEmail);
            ps.setString(6, validHours);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Failed to create pharmacy record.");
                }
                int pharmacyId = rs.getInt("pharmacy_id");
                return new Pharmacy(pharmacyId, validName, validAddress, validPhone,
                        validContactEmail, validHours);
            }
        }
    }

    /**
     * Finds a pharmacy by its primary key pharmacy_id.
     */
    public Pharmacy findById(int pharmacyId) throws SQLException {
        if (pharmacyId <= 0) {
            return null;
        }
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findById(conn, pharmacyId);
        }
    }

    public Pharmacy findById(Connection conn, int pharmacyId) throws SQLException {
        if (pharmacyId <= 0) {
            return null;
        }
        String sql = "SELECT pharmacy_id, pharmacy_name, address, phone_number, email, opening_hours "
                + "FROM pharmacies WHERE pharmacy_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, pharmacyId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapPharmacy(rs) : null;
            }
        }
    }

    /**
     * Finds a pharmacy by its owner's user_id.
     */
    public Pharmacy findByOwnerUserId(int userId) throws SQLException {
        if (userId <= 0) {
            return null;
        }
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findByOwnerUserId(conn, userId);
        }
    }

    public Pharmacy findByOwnerUserId(Connection conn, int userId) throws SQLException {
        if (userId <= 0) {
            return null;
        }
        String sql = "SELECT pharmacy_id, pharmacy_name, address, phone_number, email, opening_hours "
                + "FROM pharmacies WHERE user_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapPharmacy(rs) : null;
            }
        }
    }

    /**
     * Updates pharmacy profile details using the existing Pharmacy domain object.
     */
    public boolean updatePharmacy(Pharmacy pharmacy) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return updatePharmacy(conn, pharmacy);
        }
    }

    public boolean updatePharmacy(Connection conn, Pharmacy pharmacy) throws SQLException {
        if (pharmacy == null || pharmacy.getPharmacyId() <= 0) {
            return false;
        }
        String sql = "UPDATE pharmacies "
                + "SET pharmacy_name = ?, address = ?, phone_number = ?, email = ?, opening_hours = ? "
                + "WHERE pharmacy_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, pharmacy.getPharmacyName());
            ps.setString(2, pharmacy.getAddress());
            ps.setString(3, pharmacy.getPhoneNumber());
            ps.setString(4, pharmacy.getEmail());
            ps.setString(5, pharmacy.getOpeningHours());
            ps.setInt(6, pharmacy.getPharmacyId());
            return ps.executeUpdate() > 0;
        }
    }

    private Pharmacy mapPharmacy(ResultSet rs) throws SQLException {
        return new Pharmacy(
                rs.getInt("pharmacy_id"),
                rs.getString("pharmacy_name"),
                rs.getString("address"),
                rs.getString("phone_number"),
                rs.getString("email"),
                rs.getString("opening_hours")
        );
    }

    private String validateRequiredText(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        }
        return value.trim();
    }

    private String validateEmail(String email, String fieldName) {
        String trimmed = validateRequiredText(email, fieldName);
        if (!trimmed.contains("@")) {
            throw new IllegalArgumentException(fieldName + " must contain '@'.");
        }
        return trimmed;
    }

    private void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
        }
    }

    private void restoreAutoCommitQuietly(Connection conn) {
        try {
            conn.setAutoCommit(true);
        } catch (SQLException ignored) {
        }
    }
}
