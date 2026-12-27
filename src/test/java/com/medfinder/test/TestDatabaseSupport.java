package com.medfinder.test;

import com.medfinder.config.DatabaseConnection;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;

final class TestDatabaseSupport {

    static final byte[] TEST_SECRET =
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private static final String TEST_ENV_PREFIX = "MEDFINDER_TEST_DB_";

    private TestDatabaseSupport() {
    }

    static void requireIsolatedTestDatabase() {
        System.setProperty(DatabaseConnection.TEST_DATABASE_MODE_PROPERTY, "true");
        boolean anyTestSettingConfigured = hasAnyIsolatedTestSetting(System.getenv());
        Assumptions.assumeTrue(
                anyTestSettingConfigured,
                "Skipping database test: isolated local test database is not configured (set MEDFINDER_TEST_DB_*; see README.md).");
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (!connection.isValid(2)) {
                throw new SQLException("The isolated test database did not pass its connectivity check.");
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not verify the isolated local test database. See README.md for setup instructions.", e);
        }
    }

    private static boolean hasAnyIsolatedTestSetting(Map<String, String> environment) {
        for (Map.Entry<String, String> entry : environment.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key != null && key.startsWith(TEST_ENV_PREFIX)
                    && value != null && !value.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    static void cleanupAndVerify(List<Integer> reservationIds,
                                 List<Integer> pharmacyIds,
                                 List<Integer> medicineIds,
                                 List<Integer> userIds) {
        System.setProperty(DatabaseConnection.TEST_DATABASE_MODE_PROPERTY, "true");
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                for (int rId : reservationIds) {
                    execDelete(conn, "DELETE FROM reservation_items WHERE reservation_id = ?", rId);
                    execDelete(conn, "DELETE FROM reservations WHERE reservation_id = ?", rId);
                }
                for (int pId : pharmacyIds) {
                    execDelete(conn, "DELETE FROM inventory WHERE pharmacy_id = ?", pId);
                }
                for (int mId : medicineIds) {
                    execDelete(conn, "DELETE FROM medicines WHERE medicine_id = ?", mId);
                }
                for (int pId : pharmacyIds) {
                    execDelete(conn, "DELETE FROM pharmacies WHERE pharmacy_id = ?", pId);
                }
                for (int uId : userIds) {
                    execDelete(conn, "DELETE FROM customer_profiles WHERE user_id = ?", uId);
                    execDelete(conn, "DELETE FROM pharmacies WHERE user_id = ?", uId);
                    execDelete(conn, "DELETE FROM users WHERE user_id = ?", uId);
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw new AssertionError("Test cleanup failed and was rolled back: " + e.getMessage(), e);
            }
        } catch (SQLException e) {
            throw new AssertionError("Failed to open cleanup connection: " + e.getMessage(), e);
        }

        try (Connection verify = DatabaseConnection.getConnection()) {
            if (countTracked(verify, "reservations", "reservation_id", reservationIds) != 0) {
                throw new AssertionError("Cleanup verification failed: tracked reservations still remain.");
            }
            if (countTracked(verify, "pharmacies", "pharmacy_id", pharmacyIds) != 0) {
                throw new AssertionError("Cleanup verification failed: tracked pharmacies still remain.");
            }
            if (countTracked(verify, "medicines", "medicine_id", medicineIds) != 0) {
                throw new AssertionError("Cleanup verification failed: tracked medicines still remain.");
            }
            if (countTracked(verify, "users", "user_id", userIds) != 0) {
                throw new AssertionError("Cleanup verification failed: tracked users still remain.");
            }
        } catch (SQLException e) {
            throw new AssertionError("Cleanup verification query failed: " + e.getMessage(), e);
        }
    }

    private static void execDelete(Connection conn, String sql, int id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private static int countTracked(Connection conn, String table, String col, List<Integer> ids)
            throws SQLException {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        int total = 0;
        String sql = "SELECT COUNT(*) FROM " + table + " WHERE " + col + " = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int id : ids) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        total += rs.getInt(1);
                    }
                }
            }
        }
        return total;
    }
}
