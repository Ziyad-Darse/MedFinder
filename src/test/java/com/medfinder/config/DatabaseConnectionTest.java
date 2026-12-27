package com.medfinder.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class DatabaseConnectionTest {

    private static final String GUARD_TOKEN = "0123456789abcdef0123456789abcdef";
    private static final Map<String, String> VALID_ENVIRONMENT = Map.of(
            "MEDFINDER_TEST_DB_HOST", "127.0.0.1",
            "MEDFINDER_TEST_DB_PORT", "5432",
            "MEDFINDER_TEST_DB_NAME", "medfinder_test",
            "MEDFINDER_TEST_DB_USER", "medfinder_test",
            "MEDFINDER_TEST_DB_PASSWORD", "local-test-password",
            "MEDFINDER_TEST_DB_GUARD_TOKEN", GUARD_TOKEN,
            "MEDFINDER_TEST_DB_SYSTEM_IDENTIFIER", "7439382165074135789");

    @Test
    void doesNotFallBackToApplicationEnvironmentOrDotenvSettings() {
        AtomicInteger connectionAttempts = new AtomicInteger();
        Map<String, String> applicationSettings = Map.of(
                "DB_HOST", "db.example.supabase.co",
                "DB_PORT", "5432",
                "DB_NAME", "postgres",
                "DB_USER", "postgres.project",
                "DB_PASSWORD", "application-password");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        applicationSettings, (url, properties) -> {
                            connectionAttempts.incrementAndGet();
                            return null;
                        }));

        assertTrue(error.getMessage().contains("MEDFINDER_TEST_DB_HOST"));
        assertEquals(0, connectionAttempts.get());
    }

    @Test
    void rejectsMissingOrInvalidLocalSystemIdentifierBeforeOpeningAConnection() {
        AtomicInteger connectionAttempts = new AtomicInteger();
        Map<String, String> missingIdentifier = new HashMap<>(VALID_ENVIRONMENT);
        missingIdentifier.remove("MEDFINDER_TEST_DB_SYSTEM_IDENTIFIER");
        Map<String, String> invalidIdentifier =
                withSetting(VALID_ENVIRONMENT, "MEDFINDER_TEST_DB_SYSTEM_IDENTIFIER", "not-a-number");

        assertThrows(IllegalStateException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        missingIdentifier, (url, properties) -> {
                            connectionAttempts.incrementAndGet();
                            return null;
                        }));
        assertThrows(IllegalStateException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        invalidIdentifier, (url, properties) -> {
                            connectionAttempts.incrementAndGet();
                            return null;
                        }));

        assertEquals(0, connectionAttempts.get());
    }

    @Test
    void rejectsHostedAndNonLoopbackTargetsBeforeOpeningAConnection() {
        AtomicInteger connectionAttempts = new AtomicInteger();
        Map<String, String> hostedEnvironment =
                withSetting(VALID_ENVIRONMENT, "MEDFINDER_TEST_DB_HOST", "db.example.supabase.co");
        Map<String, String> hostnameEnvironment =
                withSetting(VALID_ENVIRONMENT, "MEDFINDER_TEST_DB_HOST", "localhost");

        assertThrows(IllegalStateException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        hostedEnvironment, (url, properties) -> {
                            connectionAttempts.incrementAndGet();
                            return null;
                        }));
        assertThrows(IllegalStateException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        hostnameEnvironment, (url, properties) -> {
                            connectionAttempts.incrementAndGet();
                            return null;
                        }));

        assertEquals(0, connectionAttempts.get());
    }

    @Test
    void rejectsMalformedPortAndDatabaseNameBeforeOpeningAConnection() {
        AtomicInteger connectionAttempts = new AtomicInteger();
        Map<String, String> malformedPort =
                withSetting(VALID_ENVIRONMENT, "MEDFINDER_TEST_DB_PORT", "5432?target_session_attrs=any");
        Map<String, String> unsafeDatabaseName =
                withSetting(VALID_ENVIRONMENT, "MEDFINDER_TEST_DB_NAME", "medfinder_test?options=...");

        assertThrows(IllegalStateException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        malformedPort, (url, properties) -> {
                            connectionAttempts.incrementAndGet();
                            return null;
                        }));
        assertThrows(IllegalStateException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        unsafeDatabaseName, (url, properties) -> {
                            connectionAttempts.incrementAndGet();
                            return null;
                        }));

        assertEquals(0, connectionAttempts.get());
    }

    @Test
    void closesConnectionWhenDatabaseIdentityDoesNotMatch() {
        AtomicBoolean closed = new AtomicBoolean();
        Connection connection = fakeConnection(
                "production", "medfinder_test", "medfinder_test", GUARD_TOKEN, "127.0.0.1",
                "7439382165074135789", closed);

        assertThrows(SQLException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        VALID_ENVIRONMENT, (url, properties) -> connection));

        assertTrue(closed.get());
    }

    @Test
    void closesConnectionWhenLoginRoleOrGuardMarkerDoesNotMatch() {
        AtomicBoolean wrongRoleClosed = new AtomicBoolean();
        Connection wrongRole = fakeConnection(
                "medfinder_test", "production_user", "production_user",
                GUARD_TOKEN, "127.0.0.1", "7439382165074135789", wrongRoleClosed);
        AtomicBoolean wrongMarkerClosed = new AtomicBoolean();
        Connection wrongMarker = fakeConnection(
                "medfinder_test", "medfinder_test", "medfinder_test",
                "different-local-marker-0123456789", "127.0.0.1",
                "7439382165074135789", wrongMarkerClosed);

        assertThrows(SQLException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        VALID_ENVIRONMENT, (url, properties) -> wrongRole));
        assertThrows(SQLException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        VALID_ENVIRONMENT, (url, properties) -> wrongMarker));

        assertTrue(wrongRoleClosed.get());
        assertTrue(wrongMarkerClosed.get());
    }

    @Test
    void closesConnectionWhenPostgresSystemIdentifierDoesNotMatchLocalCluster() {
        AtomicBoolean closed = new AtomicBoolean();
        Connection connection = fakeConnection(
                "medfinder_test", "medfinder_test", "medfinder_test", GUARD_TOKEN, "127.0.0.1",
                "9876543210123456789", closed);

        assertThrows(SQLException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        VALID_ENVIRONMENT, (url, properties) -> connection));

        assertTrue(closed.get());
    }

    @Test
    void closesConnectionWhenPostgresServerAddressIsNotLoopback() {
        AtomicBoolean closed = new AtomicBoolean();
        Connection connection = fakeConnection(
                "medfinder_test", "medfinder_test", "medfinder_test", GUARD_TOKEN, "10.0.0.4",
                "7439382165074135789", closed);

        assertThrows(SQLException.class,
                () -> DatabaseConnection.openIsolatedTestConnection(
                        VALID_ENVIRONMENT, (url, properties) -> connection));

        assertTrue(closed.get());
    }

    @Test
    void verifiesLocalDatabaseIdentityBeforeReturningConnection() throws Exception {
        AtomicBoolean closed = new AtomicBoolean();
        Connection expectedConnection = fakeConnection(
                "medfinder_test", "medfinder_test", "medfinder_test", GUARD_TOKEN, "127.0.0.1",
                "7439382165074135789", closed);

        try (Connection connection = DatabaseConnection.openIsolatedTestConnection(
                VALID_ENVIRONMENT, (url, properties) -> {
                    assertEquals("jdbc:postgresql://127.0.0.1:5432/medfinder_test", url);
                    assertEquals("medfinder_test", properties.getProperty("user"));
                    assertEquals("disable", properties.getProperty("sslmode"));
                    return expectedConnection;
                })) {
            assertSame(expectedConnection, connection);
            assertFalse(closed.get());
        }

        assertTrue(closed.get());
    }

    @Test
    void formatsIpv6LoopbackAsALocalJdbcTarget() throws Exception {
        Map<String, String> ipv6Environment =
                withSetting(VALID_ENVIRONMENT, "MEDFINDER_TEST_DB_HOST", "::1");
        AtomicBoolean closed = new AtomicBoolean();
        Connection expectedConnection = fakeConnection(
                "medfinder_test", "medfinder_test", "medfinder_test", GUARD_TOKEN, "::1",
                "7439382165074135789", closed);

        try (Connection connection = DatabaseConnection.openIsolatedTestConnection(
                ipv6Environment, (url, properties) -> {
                    assertEquals("jdbc:postgresql://[::1]:5432/medfinder_test", url);
                    return expectedConnection;
                })) {
            assertSame(expectedConnection, connection);
        }
    }

    private static Map<String, String> withSetting(Map<String, String> source, String key, String value) {
        Map<String, String> copy = new HashMap<>(source);
        copy.put(key, value);
        return copy;
    }

    private static Connection fakeConnection(String database, String sessionUser, String currentUser,
                                             String guardToken, String serverAddress, String systemIdentifier,
                                             AtomicBoolean closed) {
        AtomicInteger rowIndex = new AtomicInteger();
        String[] row = {database, sessionUser, currentUser, guardToken, serverAddress, systemIdentifier};

        ResultSet resultSet = proxy(ResultSet.class, (proxy, method, args) -> {
            if (method.getName().equals("next")) {
                return rowIndex.getAndIncrement() == 0;
            }
            if (method.getName().equals("getString")) {
                return row[(Integer) args[0] - 1];
            }
            if (method.getName().equals("wasNull")) {
                return false;
            }
            return defaultValue(method.getReturnType());
        });

        Statement statement = proxy(Statement.class, (proxy, method, args) -> {
            if (method.getName().equals("executeQuery")) {
                String sql = (String) args[0];
                if (!sql.contains("public.medfinder_test_guard")
                        || !sql.contains("public.medfinder_test_system_identifier()")) {
                    throw new SQLException("Unexpected SQL before test database verification.");
                }
                return resultSet;
            }
            return defaultValue(method.getReturnType());
        });

        return proxy(Connection.class, (proxy, method, args) -> {
            if (method.getName().equals("createStatement")) {
                return statement;
            }
            if (method.getName().equals("close")) {
                closed.set(true);
                return null;
            }
            if (method.getName().equals("isClosed")) {
                return closed.get();
            }
            return defaultValue(method.getReturnType());
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0F;
        }
        return 0D;
    }
}
