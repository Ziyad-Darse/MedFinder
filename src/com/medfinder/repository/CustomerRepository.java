package com.medfinder.repository;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.model.Customer;
import com.medfinder.model.User;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class CustomerRepository {

    private static final String DUPLICATE_KEY_SQL_STATE = "23505";

    private final UserRepository userRepository;

    public CustomerRepository() {
        this.userRepository = new UserRepository();
    }

    /**
     * Creates a customer account by inserting into users and customer_profiles
     * inside a single atomic JDBC transaction.
     */
    public Customer createCustomer(String username, String email, String rawPassword,
                                   String phoneNumber, String address) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Customer customer = createCustomer(conn, username, email, rawPassword, phoneNumber, address);
                conn.commit();
                return customer;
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
    public Customer createCustomer(Connection conn, String username, String email, String rawPassword,
                                   String phoneNumber, String address) throws SQLException {
        String validPhone = validateRequiredText(phoneNumber, "Phone number");
        String validAddress = validateRequiredText(address, "Address");

        User createdUser = userRepository.createUser(conn, username, email, rawPassword, "CUSTOMER");

        String sql = "INSERT INTO customer_profiles (user_id, role, phone_number, address) "
                + "VALUES (?, 'CUSTOMER', ?, ?)";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, createdUser.getUserId());
            ps.setString(2, validPhone);
            ps.setString(3, validAddress);
            ps.executeUpdate();
        }

        return new Customer(
                createdUser.getUserId(),
                createdUser.getUsername(),
                createdUser.getEmail(),
                validPhone,
                validAddress
        );
    }

    /**
     * Finds a customer by user_id without exposing password_hash.
     */
    public Customer findByUserId(int userId) throws SQLException {
        if (userId <= 0) {
            return null;
        }
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findByUserId(conn, userId);
        }
    }

    public Customer findByUserId(Connection conn, int userId) throws SQLException {
        if (userId <= 0) {
            return null;
        }
        String sql = "SELECT u.user_id, u.username, u.email, cp.phone_number, cp.address "
                + "FROM users u "
                + "JOIN customer_profiles cp ON u.user_id = cp.user_id "
                + "WHERE u.user_id = ? AND u.role = 'CUSTOMER'";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new Customer(
                        rs.getInt("user_id"),
                        rs.getString("username"),
                        rs.getString("email"),
                        rs.getString("phone_number"),
                        rs.getString("address")
                );
            }
        }
    }

    /**
     * Updates a customer's account and profile fields atomically.
     */
    public boolean updateCustomerProfile(int userId, String username, String email,
                                         String phoneNumber, String address) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean updated = updateCustomerProfile(conn, userId, username, email, phoneNumber, address);
                if (updated) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return updated;
            } catch (SQLException | RuntimeException ex) {
                rollbackQuietly(conn);
                throw ex;
            } finally {
                restoreAutoCommitQuietly(conn);
            }
        }
    }

    public boolean updateCustomerProfile(Connection conn, int userId, String username, String email,
                                         String phoneNumber, String address) throws SQLException {
        if (userId <= 0) {
            return false;
        }
        String validUsername = validateRequiredText(username, "Username");
        String validEmail = validateEmail(email);
        String validPhone = validateRequiredText(phoneNumber, "Phone number");
        String validAddress = validateRequiredText(address, "Address");

        String updateUserSql = "UPDATE users SET username = ?, email = ? "
                + "WHERE user_id = ? AND role = 'CUSTOMER'";
        String updateProfileSql = "UPDATE customer_profiles SET phone_number = ?, address = ? "
                + "WHERE user_id = ?";

        try (PreparedStatement psUser = conn.prepareStatement(updateUserSql);
             PreparedStatement psProfile = conn.prepareStatement(updateProfileSql)) {

            psUser.setString(1, validUsername);
            psUser.setString(2, validEmail);
            psUser.setInt(3, userId);
            int userRows = psUser.executeUpdate();
            if (userRows == 0) {
                return false;
            }

            psProfile.setString(1, validPhone);
            psProfile.setString(2, validAddress);
            psProfile.setInt(3, userId);
            int profileRows = psProfile.executeUpdate();
            return profileRows > 0;
        } catch (SQLException e) {
            if (DUPLICATE_KEY_SQL_STATE.equals(e.getSQLState())) {
                throw new IllegalArgumentException("Username or email is already registered.");
            }
            throw e;
        }
    }

    private String validateRequiredText(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        }
        return value.trim();
    }

    private String validateEmail(String email) {
        String trimmed = validateRequiredText(email, "Email");
        if (!trimmed.contains("@")) {
            throw new IllegalArgumentException("Email must be a valid non-empty address containing '@'.");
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
