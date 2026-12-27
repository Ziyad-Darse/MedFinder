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

    // Prevent instantiation of utility class
    private DatabaseConnection() {
    }

    /**
     * Opens a JDBC connection to the Supabase PostgreSQL Session Pooler using SSL.
     * Reads credentials from environment variables first, then falls back to a local .env file.
     */
    public static Connection getConnection() throws SQLException {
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
