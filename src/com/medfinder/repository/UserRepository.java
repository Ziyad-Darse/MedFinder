package com.medfinder.repository;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.model.User;
import com.medfinder.util.PasswordUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class UserRepository {

    private static final String DUPLICATE_KEY_SQL_STATE = "23505";

    /**
     * Finds a user by primary key without selecting or exposing password_hash.
     */
    public User findById(int userId) throws SQLException {
        if (userId <= 0) {
            return null;
        }
        String sql = "SELECT user_id, username, email, role FROM users WHERE user_id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapSafeUser(rs) : null;
            }
        }
    }

    /**
     * Finds a user by username (case-insensitive) without selecting password_hash.
     */
    public User findByUsername(String username) throws SQLException {
        if (username == null || username.trim().isEmpty()) {
            return null;
        }
        String sql = "SELECT user_id, username, email, role FROM users WHERE LOWER(username) = LOWER(?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapSafeUser(rs) : null;
            }
        }
    }

    /**
     * Finds a user by login email (case-insensitive) without selecting password_hash.
     */
    public User findByEmail(String email) throws SQLException {
        if (email == null || email.trim().isEmpty()) {
            return null;
        }
        String sql = "SELECT user_id, username, email, role FROM users WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapSafeUser(rs) : null;
            }
        }
    }

    /**
     * Authenticates a user by username or email and verifies the password against password_hash.
     * Returns a safe User object without password_hash on success, or null on failure.
     */
    public User authenticate(String usernameOrEmail, String rawPassword) throws SQLException {
        if (usernameOrEmail == null || usernameOrEmail.trim().isEmpty()
                || rawPassword == null || rawPassword.isEmpty()) {
            return null;
        }

        String sql = "SELECT user_id, username, email, password_hash, role, is_prototype "
                + "FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?)";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            String identifier = usernameOrEmail.trim();
            ps.setString(1, identifier);
            ps.setString(2, identifier);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                if (rs.getBoolean("is_prototype")) {
                    return null;
                }
                String storedHash = rs.getString("password_hash");
                if (!PasswordUtil.verifyPassword(rawPassword, storedHash)) {
                    return null;
                }
                return mapSafeUser(rs);
            }
        }
    }

    /**
     * Creates a new user with a salted PBKDF2 password hash.
     * Note: Role-specific profiles (customer_profiles / pharmacies) are created in their own repositories.
     */
    public User createUser(String username, String email, String rawPassword, String role) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return createUser(conn, username, email, rawPassword, role);
        }
    }

    /**
     * Transaction-friendly overload for creating a user inside an existing Connection/transaction.
     */
    public User createUser(Connection conn, String username, String email,
                           String rawPassword, String role) throws SQLException {
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Username cannot be null or blank.");
        }
        if (email == null || email.trim().isEmpty() || !email.contains("@")) {
            throw new IllegalArgumentException("Email must be a valid non-empty address containing '@'.");
        }
        if (role == null || (!"CUSTOMER".equalsIgnoreCase(role.trim()) && !"PHARMACY".equalsIgnoreCase(role.trim()))) {
            throw new IllegalArgumentException("Role must be CUSTOMER or PHARMACY.");
        }

        String normalizedUsername = username.trim();
        String normalizedEmail = email.trim();
        String normalizedRole = role.trim().toUpperCase();
        String passwordHash = PasswordUtil.hashPassword(rawPassword);

        String sql = "INSERT INTO users (username, email, password_hash, role) "
                + "VALUES (?, ?, ?, ?) RETURNING user_id";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, normalizedUsername);
            ps.setString(2, normalizedEmail);
            ps.setString(3, passwordHash);
            ps.setString(4, normalizedRole);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Failed to create user record.");
                }
                int userId = rs.getInt("user_id");
                return new User(userId, normalizedUsername, normalizedEmail, normalizedRole);
            }
        } catch (SQLException e) {
            if (DUPLICATE_KEY_SQL_STATE.equals(e.getSQLState())) {
                throw new IllegalArgumentException("Username or email is already registered.");
            }
            throw e;
        }
    }

    private User mapSafeUser(ResultSet rs) throws SQLException {
        return new User(
                rs.getInt("user_id"),
                rs.getString("username"),
                rs.getString("email"),
                rs.getString("role")
        );
    }
}
