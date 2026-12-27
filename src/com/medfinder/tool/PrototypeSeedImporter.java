package com.medfinder.tool;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.util.PasswordUtil;
import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Standalone, idempotent, single-transaction importer for the MedFinder prototype seed dataset.
 * Never overwrites existing real pharmacy, user, medicine, or inventory records.
 */
public class PrototypeSeedImporter {

    public static final int MAX_PRIMARY_PHONE_LENGTH = 30;
    public static final int MAX_SECONDARY_PHONE_LENGTH = 60;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public static final class PhonePair {
        private final String primary;
        private final String secondary;

        public PhonePair(String primary, String secondary) {
            this.primary = primary;
            this.secondary = secondary;
        }

        public String getPrimary() {
            return primary;
        }

        public String getSecondary() {
            return secondary;
        }
    }

    public static final class ImportSummary {
        public int pharmaciesInserted;
        public int pharmaciesSkipped;
        public int pharmaciesFailed;
        public int medicinesInserted;
        public int medicinesSkipped;
        public int medicinesFailed;
        public int inventoryInserted;
        public int inventorySkipped;
        public int inventoryFailed;

        @Override
        public String toString() {
            return String.format(
                    "ImportSummary{pharmacies(ins=%d, skip=%d, fail=%d), medicines(ins=%d, skip=%d, fail=%d), inventory(ins=%d, skip=%d, fail=%d)}",
                    pharmaciesInserted, pharmaciesSkipped, pharmaciesFailed,
                    medicinesInserted, medicinesSkipped, medicinesFailed,
                    inventoryInserted, inventorySkipped, inventoryFailed);
        }
    }

    public static void main(String[] args) {
        Path seedDir = (args != null && args.length > 0 && args[0] != null && !args[0].trim().isEmpty())
                ? Paths.get(args[0].trim())
                : Paths.get("docs", "data-research", "prototype-seed");

        try (Connection conn = DatabaseConnection.getConnection()) {
            ImportSummary summary = importAll(conn, seedDir);
            System.out.println("Prototype seed import completed successfully:");
            System.out.println(summary);
        } catch (Exception e) {
            System.err.println("Prototype seed import failed and was rolled back: " + e.getMessage());
            System.exit(1);
        }
    }

    /**
     * Imports pharmacies, medicines, and inventory in a single JDBC transaction.
     */
    public static ImportSummary importAll(Connection conn, Path seedDir) throws IOException, SQLException {
        if (conn == null) {
            throw new IllegalArgumentException("Connection cannot be null.");
        }
        if (seedDir == null) {
            throw new IllegalArgumentException("Seed directory cannot be null.");
        }

        List<Map<String, String>> pharmacyRows = parseCsv(seedDir.resolve("pharmacies_prototype.csv"));
        List<Map<String, String>> medicineRows = parseCsv(seedDir.resolve("medicines_prototype.csv"));
        List<Map<String, String>> inventoryRows = parseCsv(seedDir.resolve("inventory_prototype.csv"));

        ImportSummary summary = new ImportSummary();
        boolean previousAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);

        try {
            Map<String, Integer> pharmacyIdMap = importPharmacies(conn, pharmacyRows, summary);
            Map<String, Integer> medicineIdMap = importMedicines(conn, medicineRows, summary);
            importInventory(conn, inventoryRows, pharmacyIdMap, medicineIdMap, summary);
            conn.commit();
            return summary;
        } catch (Exception ex) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
                // Keep original exception
            }
            if (ex instanceof RuntimeException) {
                throw (RuntimeException) ex;
            }
            if (ex instanceof SQLException) {
                throw (SQLException) ex;
            }
            if (ex instanceof IOException) {
                throw (IOException) ex;
            }
            throw new IllegalStateException("Import failed: " + ex.getMessage(), ex);
        } finally {
            try {
                conn.setAutoCommit(previousAutoCommit);
            } catch (SQLException ignored) {
                // Best effort restore
            }
        }
    }

    private static Map<String, Integer> importPharmacies(
            Connection conn, List<Map<String, String>> rows, ImportSummary summary) throws SQLException {

        Map<String, Integer> idMap = new HashMap<>();
        String findSql = "SELECT pharmacy_id FROM pharmacies WHERE external_id = ?";
        String insertUserSql = "INSERT INTO users (username, email, password_hash, role, is_prototype) "
                + "VALUES (?, ?, ?, 'PHARMACY', TRUE) RETURNING user_id";
        String insertPharmSql = "INSERT INTO pharmacies "
                + "(user_id, role, pharmacy_name, address, phone_number, secondary_phone, email, opening_hours, "
                + "latitude, longitude, source_url, external_id, is_prototype) "
                + "VALUES (?, 'PHARMACY', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE) RETURNING pharmacy_id";

        try (PreparedStatement psFind = conn.prepareStatement(findSql);
             PreparedStatement psUser = conn.prepareStatement(insertUserSql);
             PreparedStatement psPharm = conn.prepareStatement(insertPharmSql)) {

            for (Map<String, String> row : rows) {
                String extId = requireText(row.get("pharmacy_id"), "pharmacy_id");
                String name = buildPharmacyName(row.get("pharmacy_name"), row.get("branch_name"));
                String address = requireText(row.get("address"), "address");
                PhonePair phones = normalizePhone(requireText(row.get("phone_number"), "phone_number"));
                String publicEmail = requireText(row.get("email"), "email");
                String hours = requireText(row.get("opening_hours"), "opening_hours");
                String sourceUrl = trimToEmpty(row.get("source_url"));

                double lat = parseLatitude(row.get("latitude"));
                double lon = parseLongitude(row.get("longitude"));

                // Check idempotently by external_id
                psFind.setString(1, extId);
                try (ResultSet rs = psFind.executeQuery()) {
                    if (rs.next()) {
                        idMap.put(extId, rs.getInt("pharmacy_id"));
                        summary.pharmaciesSkipped++;
                        continue;
                    }
                }

                String syntheticUsername = buildSyntheticUsername(extId);
                String syntheticEmail = buildSyntheticEmail(extId);
                String passwordHash = hashRandomSecret();

                psUser.setString(1, syntheticUsername);
                psUser.setString(2, syntheticEmail);
                psUser.setString(3, passwordHash);
                int userId;
                try (ResultSet rs = psUser.executeQuery()) {
                    if (!rs.next()) {
                        summary.pharmaciesFailed++;
                        throw new SQLException("Failed to insert synthetic user for " + extId);
                    }
                    userId = rs.getInt("user_id");
                }

                psPharm.setInt(1, userId);
                psPharm.setString(2, name);
                psPharm.setString(3, address);
                psPharm.setString(4, phones.getPrimary());
                if (phones.getSecondary().isEmpty()) {
                    psPharm.setNull(5, Types.VARCHAR);
                } else {
                    psPharm.setString(5, phones.getSecondary());
                }
                psPharm.setString(6, publicEmail);
                psPharm.setString(7, hours);
                psPharm.setDouble(8, lat);
                psPharm.setDouble(9, lon);
                if (sourceUrl.isEmpty()) {
                    psPharm.setNull(10, Types.VARCHAR);
                } else {
                    psPharm.setString(10, sourceUrl);
                }
                psPharm.setString(11, extId);

                try (ResultSet rs = psPharm.executeQuery()) {
                    if (!rs.next()) {
                        summary.pharmaciesFailed++;
                        throw new SQLException("Failed to insert prototype pharmacy for " + extId);
                    }
                    idMap.put(extId, rs.getInt("pharmacy_id"));
                    summary.pharmaciesInserted++;
                }
            }
        }
        return idMap;
    }

    private static Map<String, Integer> importMedicines(
            Connection conn, List<Map<String, String>> rows, ImportSummary summary) throws SQLException {

        Map<String, Integer> idMap = new HashMap<>();
        String findSql = "SELECT medicine_id FROM medicines WHERE external_code = ? OR LOWER(medicine_name) = LOWER(?)";
        String insertSql = "INSERT INTO medicines (medicine_name, description, category, manufacturer, external_code, is_prototype) "
                + "VALUES (?, ?, ?, ?, ?, TRUE) RETURNING medicine_id";

        try (PreparedStatement psFind = conn.prepareStatement(findSql);
             PreparedStatement psInsert = conn.prepareStatement(insertSql)) {

            for (Map<String, String> row : rows) {
                String code = requireText(row.get("medicine_code"), "medicine_code");
                String name = requireText(row.get("medicine_name"), "medicine_name");
                String desc = trimToEmpty(row.get("description"));
                String cat = trimToEmpty(row.get("category"));
                String mfg = trimToEmpty(row.get("manufacturer"));

                psFind.setString(1, code);
                psFind.setString(2, name);
                try (ResultSet rs = psFind.executeQuery()) {
                    if (rs.next()) {
                        idMap.put(code, rs.getInt("medicine_id"));
                        summary.medicinesSkipped++;
                        continue;
                    }
                }

                psInsert.setString(1, name);
                psInsert.setString(2, desc);
                psInsert.setString(3, cat);
                psInsert.setString(4, mfg);
                psInsert.setString(5, code);

                try (ResultSet rs = psInsert.executeQuery()) {
                    if (!rs.next()) {
                        summary.medicinesFailed++;
                        throw new SQLException("Failed to insert medicine " + code);
                    }
                    idMap.put(code, rs.getInt("medicine_id"));
                    summary.medicinesInserted++;
                }
            }
        }
        return idMap;
    }

    private static void importInventory(
            Connection conn,
            List<Map<String, String>> rows,
            Map<String, Integer> pharmacyIdMap,
            Map<String, Integer> medicineIdMap,
            ImportSummary summary) throws SQLException {

        String insertSql = "INSERT INTO inventory "
                + "(pharmacy_id, medicine_id, price, quantity_available, is_estimated, generated_at, updated_at) "
                + "VALUES (?, ?, ?, ?, TRUE, ?, ?) "
                + "ON CONFLICT (pharmacy_id, medicine_id) DO NOTHING";

        Timestamp now = Timestamp.from(Instant.now());
        try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
            for (Map<String, String> row : rows) {
                String extPharmId = requireText(row.get("pharmacy_id"), "pharmacy_id");
                String extMedCode = requireText(row.get("medicine_code"), "medicine_code");

                Integer pharmacyId = pharmacyIdMap.get(extPharmId);
                Integer medicineId = medicineIdMap.get(extMedCode);
                if (pharmacyId == null) {
                    summary.inventoryFailed++;
                    throw new IllegalArgumentException("Unknown pharmacy_id in inventory CSV: " + extPharmId);
                }
                if (medicineId == null) {
                    summary.inventoryFailed++;
                    throw new IllegalArgumentException("Unknown medicine_code in inventory CSV: " + extMedCode);
                }

                BigDecimal price = parseNonNegativePrice(row.get("price_etb"));
                int qty = parseNonNegativeInt(row.get("quantity_available"));

                ps.setInt(1, pharmacyId);
                ps.setInt(2, medicineId);
                ps.setBigDecimal(3, price);
                ps.setInt(4, qty);
                ps.setTimestamp(5, now);
                ps.setTimestamp(6, now);

                int affected = ps.executeUpdate();
                if (affected > 0) {
                    summary.inventoryInserted++;
                } else {
                    summary.inventorySkipped++;
                }
            }
        }
    }

    // ==================== Helpers (Package/Public for Unit Testing) ====================

    public static PhonePair normalizePhone(String rawPhone) {
        String clean = requireText(rawPhone, "phone_number");
        String[] parts = clean.split("[/,;]+");
        String primary = parts[0].trim();
        if (primary.isEmpty()) {
            throw new IllegalArgumentException("Primary phone cannot be blank.");
        }
        if (primary.length() > MAX_PRIMARY_PHONE_LENGTH) {
            throw new IllegalArgumentException("Primary phone exceeds " + MAX_PRIMARY_PHONE_LENGTH + " chars: " + primary);
        }
        StringBuilder secondary = new StringBuilder();
        for (int i = 1; i < parts.length; i++) {
            String extra = parts[i].trim();
            if (!extra.isEmpty()) {
                if (secondary.length() > 0) {
                    secondary.append("; ");
                }
                secondary.append(extra);
            }
        }
        String secStr = secondary.toString();
        if (secStr.length() > MAX_SECONDARY_PHONE_LENGTH) {
            secStr = secStr.substring(0, MAX_SECONDARY_PHONE_LENGTH);
        }
        return new PhonePair(primary, secStr);
    }

    public static double parseLatitude(String raw) {
        double val = parseFiniteDouble(raw, "latitude");
        if (val < -90.0 || val > 90.0) {
            throw new IllegalArgumentException("Latitude out of range [-90, 90]: " + val);
        }
        return val;
    }

    public static double parseLongitude(String raw) {
        double val = parseFiniteDouble(raw, "longitude");
        if (val < -180.0 || val > 180.0) {
            throw new IllegalArgumentException("Longitude out of range [-180, 180]: " + val);
        }
        return val;
    }

    public static BigDecimal parseNonNegativePrice(String raw) {
        String clean = requireText(raw, "price_etb");
        BigDecimal price = new BigDecimal(clean);
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Price cannot be negative: " + clean);
        }
        return price;
    }

    public static int parseNonNegativeInt(String raw) {
        String clean = requireText(raw, "quantity_available");
        int qty = Integer.parseInt(clean);
        if (qty < 0) {
            throw new IllegalArgumentException("Quantity cannot be negative: " + clean);
        }
        return qty;
    }

    public static String sanitizeStableId(String stableId) {
        String clean = requireText(stableId, "stableId").toLowerCase();
        return clean.replaceAll("[^a-z0-9._-]+", "_");
    }

    public static String buildSyntheticUsername(String stableId) {
        String username = "proto_" + sanitizeStableId(stableId);
        return username.length() > 100 ? username.substring(0, 100) : username;
    }

    public static String buildSyntheticEmail(String stableId) {
        return "proto." + sanitizeStableId(stableId) + "@medfinder-prototype.invalid";
    }

    private static String hashRandomSecret() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return PasswordUtil.hashPassword(secret);
    }

    private static String buildPharmacyName(String name, String branch) {
        String base = requireText(name, "pharmacy_name");
        String br = trimToEmpty(branch);
        if (!br.isEmpty() && !base.toLowerCase().contains(br.toLowerCase())) {
            String combined = base + " (" + br + ")";
            if (combined.length() <= 150) {
                return combined;
            }
        }
        return base.length() > 150 ? base.substring(0, 150) : base;
    }

    private static double parseFiniteDouble(String raw, String field) {
        String clean = requireText(raw, field);
        double val = Double.parseDouble(clean);
        if (!Double.isFinite(val)) {
            throw new IllegalArgumentException(field + " must be finite.");
        }
        return val;
    }

    private static String requireText(String val, String field) {
        if (val == null || val.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required field: " + field);
        }
        return val.trim();
    }

    private static String trimToEmpty(String val) {
        return val == null ? "" : val.trim();
    }

    public static List<Map<String, String>> parseCsv(Path path) throws IOException {
        List<Map<String, String>> rows = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                return rows;
            }
            List<String> headers = parseCsvLine(headerLine);
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                List<String> values = parseCsvLine(line);
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 0; i < headers.size(); i++) {
                    String val = i < values.size() ? values.get(i) : "";
                    row.put(headers.get(i), val);
                }
                rows.add(row);
            }
        }
        return rows;
    }

    public static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(c);
                }
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
