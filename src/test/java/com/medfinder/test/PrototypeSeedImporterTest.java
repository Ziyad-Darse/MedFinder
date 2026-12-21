package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.*;

import com.medfinder.tool.PrototypeSeedImporter;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class PrototypeSeedImporterTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesActualPrototypeCsvDatasetCounts() throws IOException {
        Path seedDir = Paths.get("docs", "data-research", "prototype-seed");
        List<Map<String, String>> pharmacies = PrototypeSeedImporter.parseCsv(seedDir.resolve("pharmacies_prototype.csv"));
        List<Map<String, String>> medicines = PrototypeSeedImporter.parseCsv(seedDir.resolve("medicines_prototype.csv"));
        List<Map<String, String>> inventory = PrototypeSeedImporter.parseCsv(seedDir.resolve("inventory_prototype.csv"));

        assertEquals(170, pharmacies.size());
        assertEquals(40, medicines.size());
        assertEquals(1700, inventory.size());
    }

    @Test
    void normalizesLimaMultiPhoneWithoutTruncation() {
        PrototypeSeedImporter.PhonePair pair = PrototypeSeedImporter.normalizePhone("+251 968 583 605 / +251 911 878 381");
        assertEquals("+251 968 583 605", pair.getPrimary());
        assertEquals("+251 911 878 381", pair.getSecondary());
        assertTrue(pair.getPrimary().length() <= PrototypeSeedImporter.MAX_PRIMARY_PHONE_LENGTH);
    }

    @Test
    void validatesCoordinatesPricesAndQuantities() {
        assertEquals(9.0225057, PrototypeSeedImporter.parseLatitude("9.0225057"), 1e-7);
        assertEquals(38.8546262, PrototypeSeedImporter.parseLongitude("38.8546262"), 1e-7);
        assertThrows(IllegalArgumentException.class, () -> PrototypeSeedImporter.parseLatitude("95.0"));
        assertThrows(IllegalArgumentException.class, () -> PrototypeSeedImporter.parseLongitude("-181.0"));
        assertThrows(IllegalArgumentException.class, () -> PrototypeSeedImporter.parseLatitude("NaN"));

        assertEquals(new BigDecimal("120.00"), PrototypeSeedImporter.parseNonNegativePrice("120.00"));
        assertThrows(IllegalArgumentException.class, () -> PrototypeSeedImporter.parseNonNegativePrice("-1"));
        assertEquals(0, PrototypeSeedImporter.parseNonNegativeInt("0"));
        assertThrows(IllegalArgumentException.class, () -> PrototypeSeedImporter.parseNonNegativeInt("-5"));
    }

    @Test
    void generatesSafeSyntheticEmailAndUsername() {
        String email = PrototypeSeedImporter.buildSyntheticEmail("osm:node/774899819");
        assertEquals("proto.osm_node_774899819@medfinder-prototype.invalid", email);
        String username = PrototypeSeedImporter.buildSyntheticUsername("osm:node/774899819");
        assertEquals("proto_osm_node_774899819", username);
    }

    @Test
    void importsAndSkipsDuplicatesIdempotentlyWithMockJdbc() throws Exception {
        writeSampleSeed(tempDir, false);
        MockDatabaseState state = new MockDatabaseState();
        Connection conn = createMockConnection(state);

        PrototypeSeedImporter.ImportSummary first = PrototypeSeedImporter.importAll(conn, tempDir);
        assertEquals(1, first.pharmaciesInserted);
        assertEquals(0, first.pharmaciesSkipped);
        assertEquals(1, first.medicinesInserted);
        assertEquals(1, first.inventoryInserted);
        assertEquals(1, state.commitCount.get());
        assertEquals(0, state.rollbackCount.get());

        // Second run must skip existing records without overwriting
        PrototypeSeedImporter.ImportSummary second = PrototypeSeedImporter.importAll(conn, tempDir);
        assertEquals(0, second.pharmaciesInserted);
        assertEquals(1, second.pharmaciesSkipped);
        assertEquals(0, second.medicinesInserted);
        assertEquals(1, second.medicinesSkipped);
        assertEquals(0, second.inventoryInserted);
        assertEquals(1, second.inventorySkipped);
        assertEquals(2, state.commitCount.get());
    }

    @Test
    void rollsBackTransactionOnMissingForeignKey() throws Exception {
        writeSampleSeed(tempDir, true);
        MockDatabaseState state = new MockDatabaseState();
        Connection conn = createMockConnection(state);

        assertThrows(IllegalArgumentException.class, () -> PrototypeSeedImporter.importAll(conn, tempDir));
        assertEquals(0, state.commitCount.get());
        assertEquals(1, state.rollbackCount.get());
    }

    @Test
    void userRepositoryContainsPrototypeLoginGuard() throws IOException {
        String repo = Files.readString(
                Paths.get("src", "com", "medfinder", "repository", "UserRepository.java"),
                StandardCharsets.UTF_8);
        assertTrue(repo.contains("is_prototype"), "UserRepository must inspect is_prototype during authentication.");
        assertTrue(repo.contains("rs.getBoolean(\"is_prototype\")"), "Prototype accounts must be rejected on login.");
    }

    private static void writeSampleSeed(Path dir, boolean orphanInventory) throws IOException {
        Files.writeString(dir.resolve("pharmacies_prototype.csv"),
                "pharmacy_id,pharmacy_name,branch_name,address,sub_city,neighborhood,latitude,longitude,location_origin,phone_number,phone_origin,email,email_origin,opening_hours,hours_origin,website,source_url\n"
                        + "official:lima-pharmacy,Lima Pharmacy,CMC,\"CMC, Addis Ababa\",Bole,CMC,9.0225057,38.8546262,REAL_VERIFIED,+251 968 583 605 / +251 911 878 381,REAL,demo@medfinder-prototype.local,PROTOTYPE_ESTIMATE,Mo-Sa 08:00-22:00,REAL,https://limapharmacy.org.et/,https://limapharmacy.org.et/\n",
                StandardCharsets.UTF_8);

        Files.writeString(dir.resolve("medicines_prototype.csv"),
                "medicine_code,medicine_name,generic_name,category,efda_category,description,manufacturer,source_url\n"
                        + "EFDA-06-001,Paracetamol 500 mg,Paracetamol,Painkiller,CNS,Tablet,EFDA Registered,https://example.org\n",
                StandardCharsets.UTF_8);

        String invPharmId = orphanInventory ? "unknown:pharmacy" : "official:lima-pharmacy";
        Files.writeString(dir.resolve("inventory_prototype.csv"),
                "pharmacy_id,pharmacy_name,medicine_code,medicine_name,price_etb,currency,quantity_available,data_origin\n"
                        + invPharmId + ",Lima Pharmacy,EFDA-06-001,Paracetamol 500 mg,120.00,ETB,15,PROTOTYPE_ESTIMATE\n",
                StandardCharsets.UTF_8);
    }

    // ==================== Lightweight Mock JDBC Infrastructure ====================

    private static final class MockDatabaseState {
        final AtomicBoolean autoCommit = new AtomicBoolean(true);
        final AtomicInteger commitCount = new AtomicInteger();
        final AtomicInteger rollbackCount = new AtomicInteger();
        final AtomicInteger nextId = new AtomicInteger(100);
        final Map<String, Integer> pharmaciesByExtId = new HashMap<>();
        final Map<String, Integer> medicinesByCode = new HashMap<>();
        final Set<String> inventoryPairs = new HashSet<>();
    }

    private static Connection createMockConnection(MockDatabaseState state) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getAutoCommit": return state.autoCommit.get();
                        case "setAutoCommit": state.autoCommit.set((Boolean) args[0]); return null;
                        case "commit": state.commitCount.incrementAndGet(); return null;
                        case "rollback": state.rollbackCount.incrementAndGet(); return null;
                        case "close": return null;
                        case "prepareStatement": return createMockPreparedStatement((String) args[0], state);
                        default: return null;
                    }
                });
    }

    private static PreparedStatement createMockPreparedStatement(String sql, MockDatabaseState state) {
        Map<Integer, Object> params = new HashMap<>();
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "setString":
                case "setInt":
                case "setDouble":
                case "setBigDecimal":
                case "setTimestamp":
                case "setNull":
                    params.put((Integer) args[0], args[1]);
                    return null;
                case "close":
                    return null;
                case "executeQuery":
                    return handleQuery(sql, params, state);
                case "executeUpdate":
                    return handleUpdate(sql, params, state);
                default:
                    return null;
            }
        };
        return (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class<?>[]{PreparedStatement.class},
                handler);
    }

    private static ResultSet handleQuery(String sql, Map<Integer, Object> params, MockDatabaseState state) throws SQLException {
        if (sql.startsWith("SELECT pharmacy_id FROM pharmacies")) {
            Integer id = state.pharmaciesByExtId.get(String.valueOf(params.get(1)));
            return singleIntResultSet("pharmacy_id", id);
        }
        if (sql.startsWith("INSERT INTO users")) {
            return singleIntResultSet("user_id", state.nextId.incrementAndGet());
        }
        if (sql.startsWith("INSERT INTO pharmacies")) {
            int pid = state.nextId.incrementAndGet();
            state.pharmaciesByExtId.put(String.valueOf(params.get(11)), pid);
            return singleIntResultSet("pharmacy_id", pid);
        }
        if (sql.startsWith("SELECT medicine_id FROM medicines")) {
            Integer id = state.medicinesByCode.get(String.valueOf(params.get(1)));
            return singleIntResultSet("medicine_id", id);
        }
        if (sql.startsWith("INSERT INTO medicines")) {
            int mid = state.nextId.incrementAndGet();
            state.medicinesByCode.put(String.valueOf(params.get(5)), mid);
            return singleIntResultSet("medicine_id", mid);
        }
        return singleIntResultSet("id", null);
    }

    private static int handleUpdate(String sql, Map<Integer, Object> params, MockDatabaseState state) {
        if (sql.startsWith("INSERT INTO inventory")) {
            String pair = params.get(1) + ":" + params.get(2);
            return state.inventoryPairs.add(pair) ? 1 : 0;
        }
        return 0;
    }

    private static ResultSet singleIntResultSet(String colName, Integer value) {
        AtomicBoolean read = new AtomicBoolean(false);
        return (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class<?>[]{ResultSet.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "next":
                            if (value != null && !read.getAndSet(true)) {
                                return true;
                            }
                            return false;
                        case "getInt":
                            return value != null ? value : 0;
                        case "close":
                            return null;
                        default:
                            return null;
                    }
                });
    }
}
