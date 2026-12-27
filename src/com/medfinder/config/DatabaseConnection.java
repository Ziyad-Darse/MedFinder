package com.medfinder.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public class DatabaseConnection {

    private static final String DEFAULT_PORT = "5432";
    private static final String DEFAULT_DB_NAME = "postgres";
    private static final String DEFAULT_SSL_MODE = "require";
    private static final String DEFAULT_CONNECT_TIMEOUT_SECONDS = "15";
    private static final String DEFAULT_SOCKET_TIMEOUT_SECONDS = "30";
    public static final String TEST_DATABASE_MODE_PROPERTY = "medfinder.test.database.enabled";
    private static final String TEST_DATABASE_NAME = "medfinder_test";
    private static final String TEST_DATABASE_USER = "medfinder_test";
    private static final String TEST_DATABASE_GUARD_SQL =
            "SELECT current_database(), session_user, current_user, guard_token, inet_server_addr()::text, "
            + "public.medfinder_test_system_identifier() "
            + "FROM public.medfinder_test_guard WHERE guard_id = 1";

    // Prevent instantiation of utility class
    private DatabaseConnection() {
    }

    /**
     * Opens a JDBC connection. Application mode reads DB_* settings from the environment or .env;
     * test mode accepts only the guarded isolated local test database configuration.
     */
    public static Connection getConnection() throws SQLException {
        if (Boolean.parseBoolean(System.getProperty(TEST_DATABASE_MODE_PROPERTY, "false"))) {
            return openIsolatedTestConnection(System.getenv(), DriverManager::getConnection);
        }

        return openApplicationConnection();
    }

    private static Connection openApplicationConnection() throws SQLException {
        Map<String, String> envFileValues = loadDotEnv();

        String host = getConfigValue("DB_HOST", envFileValues, null);
        String port = getConfigValue("DB_PORT", envFileValues, DEFAULT_PORT);
        String dbName = getConfigValue("DB_NAME", envFileValues, DEFAULT_DB_NAME);
        String user = getConfigValue("DB_USER", envFileValues, null);
        String password = getConfigValue("DB_PASSWORD", envFileValues, null);
        String sslMode = getConfigValue("DB_SSLMODE", envFileValues, DEFAULT_SSL_MODE);
        String connectTimeout = parsePositiveTimeout(
                getConfigValue("DB_CONNECT_TIMEOUT_SECONDS", envFileValues, DEFAULT_CONNECT_TIMEOUT_SECONDS),
                "DB_CONNECT_TIMEOUT_SECONDS");
        String socketTimeout = parsePositiveTimeout(
                getConfigValue("DB_SOCKET_TIMEOUT_SECONDS", envFileValues, DEFAULT_SOCKET_TIMEOUT_SECONDS),
                "DB_SOCKET_TIMEOUT_SECONDS");

        validateRequired("DB_HOST", host);
        validateRequired("DB_USER", user);
        validateRequired("DB_PASSWORD", password);

        String url = "jdbc:postgresql://" + host + ":" + port + "/" + dbName;

        Properties props = new Properties();
        props.setProperty("user", user);
        props.setProperty("password", password);
        props.setProperty("sslmode", sslMode);
        props.setProperty("connectTimeout", connectTimeout);
        props.setProperty("socketTimeout", socketTimeout);

        return DriverManager.getConnection(url, props);
    }

    static Connection openIsolatedTestConnection(Map<String, String> environment,
                                                 ConnectionOpener connectionOpener) throws SQLException {
        TestDatabaseConfig config = resolveTestDatabaseConfig(environment);
        String host = config.host.equals("::1") ? "[::1]" : config.host;
        String url = "jdbc:postgresql://" + host + ":" + config.port + "/" + config.database;

        Properties props = new Properties();
        props.setProperty("user", config.user);
        props.setProperty("password", config.password);
        props.setProperty("sslmode", "disable");
        props.setProperty("connectTimeout", DEFAULT_CONNECT_TIMEOUT_SECONDS);
        props.setProperty("socketTimeout", DEFAULT_SOCKET_TIMEOUT_SECONDS);
        props.setProperty("ApplicationName", "medfinder-test");

        Connection connection = connectionOpener.open(url, props);
        try {
            verifyIsolatedTestDatabase(connection, config);
            return connection;
        } catch (SQLException | RuntimeException e) {
            try {
                connection.close();
            } catch (SQLException closeFailure) {
                e.addSuppressed(closeFailure);
            }
            throw e;
        }
    }

    private static TestDatabaseConfig resolveTestDatabaseConfig(Map<String, String> environment) {
        String host = requiredTestSetting(environment, "MEDFINDER_TEST_DB_HOST");
        if (!host.equals("127.0.0.1") && !host.equals("::1")) {
            throw new IllegalStateException(
                    "MEDFINDER_TEST_DB_HOST must be the loopback IP 127.0.0.1 or ::1.");
        }

        int port;
        try {
            port = Integer.parseInt(requiredTestSetting(environment, "MEDFINDER_TEST_DB_PORT"));
        } catch (NumberFormatException e) {
            throw new IllegalStateException("MEDFINDER_TEST_DB_PORT must be an integer from 1 to 65535.");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalStateException("MEDFINDER_TEST_DB_PORT must be an integer from 1 to 65535.");
        }

        String database = requiredTestSetting(environment, "MEDFINDER_TEST_DB_NAME");
        if (!TEST_DATABASE_NAME.equals(database)) {
            throw new IllegalStateException(
                    "MEDFINDER_TEST_DB_NAME must be exactly " + TEST_DATABASE_NAME + ".");
        }

        String user = requiredTestSetting(environment, "MEDFINDER_TEST_DB_USER");
        if (!TEST_DATABASE_USER.equals(user)) {
            throw new IllegalStateException(
                    "MEDFINDER_TEST_DB_USER must be exactly " + TEST_DATABASE_USER + ".");
        }

        String password = requiredTestSetting(environment, "MEDFINDER_TEST_DB_PASSWORD");
        String guardToken = requiredTestSetting(environment, "MEDFINDER_TEST_DB_GUARD_TOKEN");
        if (guardToken.length() < 32) {
            throw new IllegalStateException("MEDFINDER_TEST_DB_GUARD_TOKEN must contain at least 32 characters.");
        }
        String systemIdentifier = requiredTestSetting(environment, "MEDFINDER_TEST_DB_SYSTEM_IDENTIFIER");
        try {
            if (Long.parseUnsignedLong(systemIdentifier) == 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            throw new IllegalStateException(
                    "MEDFINDER_TEST_DB_SYSTEM_IDENTIFIER must be a valid PostgreSQL system identifier.");
        }

        return new TestDatabaseConfig(host, port, database, user, password, guardToken, systemIdentifier);
    }

    private static String requiredTestSetting(Map<String, String> environment, String key) {
        String value = environment.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Missing required isolated database setting: " + key
                    + ". See the local test database instructions in README.md.");
        }
        return value.trim();
    }

    private static void verifyIsolatedTestDatabase(Connection connection, TestDatabaseConfig config)
            throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(TEST_DATABASE_GUARD_SQL)) {
            if (!result.next()
                    || !config.database.equals(result.getString(1))
                    || !config.user.equals(result.getString(2))
                    || !config.user.equals(result.getString(3))
                    || !config.guardToken.equals(result.getString(4))
                    || !config.host.equals(result.getString(5))
                    || !config.systemIdentifier.equals(result.getString(6))) {
                throw new SQLException(
                        "Connected database identity did not match the configured isolated test database.");
            }
        }
    }

    @FunctionalInterface
    interface ConnectionOpener {
        Connection open(String url, Properties properties) throws SQLException;
    }

    private static final class TestDatabaseConfig {
        private final String host;
        private final int port;
        private final String database;
        private final String user;
        private final String password;
        private final String guardToken;
        private final String systemIdentifier;

        private TestDatabaseConfig(String host, int port, String database, String user,
                                   String password, String guardToken, String systemIdentifier) {
            this.host = host;
            this.port = port;
            this.database = database;
            this.user = user;
            this.password = password;
            this.guardToken = guardToken;
            this.systemIdentifier = systemIdentifier;
        }
    }

    /**
     * Runs a simple SELECT version(); query to verify database connectivity.
     * Never prints passwords or sensitive connection secrets.
     */
    public static boolean testConnection() {
        String sql = "SELECT version();";

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            if (rs.next()) {
                System.out.println("Connected to PostgreSQL successfully!");
                System.out.println("Server version: " + rs.getString(1));
                return true;
            }
            System.out.println("Connected, but SELECT version() returned no rows.");
            return false;

        } catch (IllegalStateException e) {
            System.out.println("Configuration error: " + e.getMessage());
            return false;
        } catch (SQLException e) {
            System.out.println("Database connection failed: " + e.getMessage());
            return false;
        }
    }

    // Entry point for testing connectivity without modifying Main.java
    public static void main(String[] args) {
        boolean ok = testConnection();
        if (!ok) {
            System.exit(1);
        }
    }

    private static String getConfigValue(String key, Map<String, String> dotEnv, String defaultValue) {
        String envValue = System.getenv(key);
        if (envValue != null && !envValue.trim().isEmpty()) {
            return envValue.trim();
        }
        String fileValue = dotEnv.get(key);
        if (fileValue != null && !fileValue.trim().isEmpty()) {
            return fileValue.trim();
        }
        return defaultValue;
    }

    private static String parsePositiveTimeout(String rawValue, String key) {
        try {
            int seconds = Integer.parseInt(rawValue.trim());
            if (seconds <= 0) {
                throw new IllegalStateException(key + " must be greater than 0.");
            }
            return String.valueOf(seconds);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(key + " must be a valid integer.");
        }
    }

    private static void validateRequired(String key, String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Missing required database setting: " + key
                    + ". Set it as an environment variable or in a local .env file.");
        }
    }

    private static Map<String, String> loadDotEnv() {
        Map<String, String> values = new HashMap<>();
        Path envPath = Paths.get(".env");
        if (!Files.exists(envPath)) {
            return values;
        }

        try {
            List<String> lines = Files.readAllLines(envPath);
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eqIndex = line.indexOf('=');
                if (eqIndex <= 0) {
                    continue;
                }
                String key = line.substring(0, eqIndex).trim();
                String val = line.substring(eqIndex + 1).trim();

                // Strip optional surrounding quotes
                if (val.length() >= 2 &&
                        ((val.startsWith("\"") && val.endsWith("\""))
                        || (val.startsWith("'") && val.endsWith("'")))) {
                    val = val.substring(1, val.length() - 1);
                }
                values.put(key, val);
            }
        } catch (IOException e) {
            System.out.println("Warning: Could not read .env file: " + e.getMessage());
        }
        return values;
    }
}
