package com.medfinder.repository;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import com.medfinder.model.ReservationStatus;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class ReservationRepository {

    private static final String FK_VIOLATION_SQL_STATE = "23503";

    /**
     * Creates a reservation and its items in one atomic transaction.
     * Merges duplicate medicineIds and snapshots the pharmacy's current inventory price.
     */
    public Reservation createReservation(int customerId, int pharmacyId,
                                         List<ReservationItem> requestedItems) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Reservation reservation = createReservation(conn, customerId, pharmacyId, requestedItems);
                conn.commit();
                return reservation;
            } catch (SQLException | RuntimeException ex) {
                rollbackQuietly(conn);
                throw ex;
            } finally {
                restoreAutoCommitQuietly(conn);
            }
        }
    }

    public Reservation createReservation(Connection conn, int customerId, int pharmacyId,
                                         List<ReservationItem> requestedItems) throws SQLException {
        if (customerId <= 0 || pharmacyId <= 0) {
            throw new IllegalArgumentException("Customer ID and Pharmacy ID must be positive.");
        }
        if (requestedItems == null || requestedItems.isEmpty()) {
            throw new IllegalArgumentException("Reservation must include at least one item.");
        }

        // Merge duplicate medicineIds in ascending order to satisfy UNIQUE(reservation_id, medicine_id)
        Map<Integer, Integer> mergedQuantities = new TreeMap<>();
        for (ReservationItem item : requestedItems) {
            if (item == null || item.getMedicineId() <= 0 || item.getQuantity() <= 0) {
                throw new IllegalArgumentException("Each reservation item must have valid medicineId and quantity > 0.");
            }
            int medId = item.getMedicineId();
            int current = mergedQuantities.getOrDefault(medId, 0);
            try {
                mergedQuantities.put(medId, Math.addExact(current, item.getQuantity()));
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("Combined reservation quantity exceeds the allowed limit.", e);
            }
        }

        // Snapshot current inventory prices for this pharmacy
        Map<Integer, BigDecimal> unitPrices = new TreeMap<>();
        String priceSql = "SELECT price FROM inventory WHERE pharmacy_id = ? AND medicine_id = ?";
        try (PreparedStatement psPrice = conn.prepareStatement(priceSql)) {
            for (Integer medId : mergedQuantities.keySet()) {
                psPrice.setInt(1, pharmacyId);
                psPrice.setInt(2, medId);
                try (ResultSet rs = psPrice.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException(
                                "Medicine ID " + medId + " is not stocked by pharmacy ID " + pharmacyId + ".");
                    }
                    unitPrices.put(medId, rs.getBigDecimal("price"));
                }
            }
        }

        // Insert reservation header
        Reservation reservation = new Reservation(customerId, pharmacyId);
        String insertResSql = "INSERT INTO reservations (customer_id, pharmacy_id, status, created_at, updated_at) "
                + "VALUES (?, ?, 'PENDING', NOW(), NOW()) "
                + "RETURNING reservation_id, created_at, updated_at";

        try (PreparedStatement psRes = conn.prepareStatement(insertResSql)) {
            psRes.setInt(1, customerId);
            psRes.setInt(2, pharmacyId);
            try (ResultSet rs = psRes.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Failed to create reservation.");
                }
                reservation.setReservationId(rs.getInt("reservation_id"));
                reservation.setStatus(ReservationStatus.PENDING);
                reservation.setCreatedAt(toUtcLocalDateTime(rs, "created_at"));
                reservation.setUpdatedAt(toUtcLocalDateTime(rs, "updated_at"));
            }
        } catch (SQLException e) {
            if (FK_VIOLATION_SQL_STATE.equals(e.getSQLState())) {
                throw new IllegalArgumentException("Invalid customer ID or pharmacy ID.");
            }
            throw e;
        }

        // Insert merged reservation items with snapshotted unit_price
        String insertItemSql = "INSERT INTO reservation_items (reservation_id, medicine_id, quantity, unit_price) "
                + "VALUES (?, ?, ?, ?) RETURNING item_id";

        try (PreparedStatement psItem = conn.prepareStatement(insertItemSql)) {
            for (Map.Entry<Integer, Integer> entry : mergedQuantities.entrySet()) {
                int medId = entry.getKey();
                int qty = entry.getValue();
                BigDecimal unitPrice = unitPrices.get(medId);

                psItem.setInt(1, reservation.getReservationId());
                psItem.setInt(2, medId);
                psItem.setInt(3, qty);
                psItem.setBigDecimal(4, unitPrice);

                try (ResultSet rs = psItem.executeQuery()) {
                    if (!rs.next()) {
                        throw new SQLException("Failed to insert reservation item.");
                    }
                    ReservationItem savedItem = new ReservationItem(medId, qty, unitPrice.doubleValue());
                    savedItem.setItemId(rs.getInt("item_id"));
                    savedItem.setReservationId(reservation.getReservationId());
                    reservation.addItem(savedItem);
                }
            }
        }

        return reservation;
    }

    /**
     * Finds a reservation by ID, including its items and price snapshots.
     */
    public Reservation findById(int reservationId) throws SQLException {
        if (reservationId <= 0) {
            return null;
        }
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findById(conn, reservationId);
        }
    }

    public Reservation findById(Connection conn, int reservationId) throws SQLException {
        if (reservationId <= 0) {
            return null;
        }
        String sql = "SELECT reservation_id, customer_id, pharmacy_id, status, created_at, updated_at "
                + "FROM reservations WHERE reservation_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, reservationId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Reservation res = mapReservationHeader(rs);
                loadItems(conn, res);
                return res;
            }
        }
    }

    /**
     * Lists all reservations for a customer, newest first.
     */
    public ArrayList<Reservation> findByCustomerId(int customerId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findByCustomerId(conn, customerId);
        }
    }

    public ArrayList<Reservation> findByCustomerId(Connection conn, int customerId) throws SQLException {
        ArrayList<Reservation> list = new ArrayList<>();
        if (customerId <= 0) {
            return list;
        }
        String sql = "SELECT reservation_id, customer_id, pharmacy_id, status, created_at, updated_at "
                + "FROM reservations WHERE customer_id = ? "
                + "ORDER BY created_at DESC, reservation_id DESC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Reservation res = mapReservationHeader(rs);
                    loadItems(conn, res);
                    list.add(res);
                }
            }
        }
        return list;
    }

    /**
     * Lists all reservations for a pharmacy.
     */
    public ArrayList<Reservation> findByPharmacyId(int pharmacyId) throws SQLException {
        return findByPharmacyId(pharmacyId, null);
    }

    /**
     * Lists reservations for a pharmacy, optionally filtered by ReservationStatus.
     */
    public ArrayList<Reservation> findByPharmacyId(int pharmacyId, ReservationStatus status) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            return findByPharmacyId(conn, pharmacyId, status);
        }
    }

    public ArrayList<Reservation> findByPharmacyId(Connection conn, int pharmacyId,
                                                   ReservationStatus status) throws SQLException {
        ArrayList<Reservation> list = new ArrayList<>();
        if (pharmacyId <= 0) {
            return list;
        }

        String sql = (status == null)
                ? "SELECT reservation_id, customer_id, pharmacy_id, status, created_at, updated_at "
                  + "FROM reservations WHERE pharmacy_id = ? ORDER BY created_at DESC, reservation_id DESC"
                : "SELECT reservation_id, customer_id, pharmacy_id, status, created_at, updated_at "
                  + "FROM reservations WHERE pharmacy_id = ? AND status = ? ORDER BY created_at DESC, reservation_id DESC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, pharmacyId);
            if (status != null) {
                ps.setString(2, status.name());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Reservation res = mapReservationHeader(rs);
                    loadItems(conn, res);
                    list.add(res);
                }
            }
        }
        return list;
    }

    /**
     * Cancels a PENDING reservation on behalf of the owning customer.
     */
    public boolean cancelReservation(int reservationId, int customerId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean cancelled = cancelReservation(conn, reservationId, customerId);
                if (cancelled) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return cancelled;
            } catch (SQLException | RuntimeException ex) {
                rollbackQuietly(conn);
                throw ex;
            } finally {
                restoreAutoCommitQuietly(conn);
            }
        }
    }

    public boolean cancelReservation(Connection conn, int reservationId, int customerId) throws SQLException {
        if (reservationId <= 0 || customerId <= 0) {
            return false;
        }
        String lockSql = "SELECT status, customer_id FROM reservations WHERE reservation_id = ? FOR UPDATE";
        try (PreparedStatement psLock = conn.prepareStatement(lockSql)) {
            psLock.setInt(1, reservationId);
            try (ResultSet rs = psLock.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                if (rs.getInt("customer_id") != customerId) {
                    throw new IllegalArgumentException("Reservation does not belong to this customer.");
                }
                if (!ReservationStatus.PENDING.name().equals(rs.getString("status"))) {
                    return false;
                }
            }
        }

        String updateSql = "UPDATE reservations SET status = 'CANCELLED', updated_at = NOW() WHERE reservation_id = ?";
        try (PreparedStatement psUpd = conn.prepareStatement(updateSql)) {
            psUpd.setInt(1, reservationId);
            return psUpd.executeUpdate() > 0;
        }
    }

    /**
     * Rejects a PENDING reservation on behalf of the owning pharmacy.
     */
    public boolean rejectReservation(int reservationId, int pharmacyId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean rejected = rejectReservation(conn, reservationId, pharmacyId);
                if (rejected) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return rejected;
            } catch (SQLException | RuntimeException ex) {
                rollbackQuietly(conn);
                throw ex;
            } finally {
                restoreAutoCommitQuietly(conn);
            }
        }
    }

    public boolean rejectReservation(Connection conn, int reservationId, int pharmacyId) throws SQLException {
        if (reservationId <= 0 || pharmacyId <= 0) {
            return false;
        }
        String lockSql = "SELECT status, pharmacy_id FROM reservations WHERE reservation_id = ? FOR UPDATE";
        try (PreparedStatement psLock = conn.prepareStatement(lockSql)) {
            psLock.setInt(1, reservationId);
            try (ResultSet rs = psLock.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                if (rs.getInt("pharmacy_id") != pharmacyId) {
                    throw new IllegalArgumentException("Reservation does not belong to this pharmacy.");
                }
                if (!ReservationStatus.PENDING.name().equals(rs.getString("status"))) {
                    return false;
                }
            }
        }

        String updateSql = "UPDATE reservations SET status = 'REJECTED', updated_at = NOW() WHERE reservation_id = ?";
        try (PreparedStatement psUpd = conn.prepareStatement(updateSql)) {
            psUpd.setInt(1, reservationId);
            return psUpd.executeUpdate() > 0;
        }
    }

    /**
     * Atomically approves a PENDING reservation using row-level locks (FOR UPDATE)
     * on the reservation and inventory rows (ordered by medicine_id to avoid deadlocks).
     */
    public boolean approveReservation(int reservationId, int pharmacyId) throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean approved = approveReservation(conn, reservationId, pharmacyId);
                if (approved) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return approved;
            } catch (SQLException | RuntimeException ex) {
                rollbackQuietly(conn);
                throw ex;
            } finally {
                restoreAutoCommitQuietly(conn);
            }
        }
    }

    public boolean approveReservation(Connection conn, int reservationId, int pharmacyId) throws SQLException {
        if (reservationId <= 0 || pharmacyId <= 0) {
            return false;
        }

        // 1. Lock the reservation row and verify ownership and PENDING status
        String lockResSql = "SELECT status, pharmacy_id FROM reservations WHERE reservation_id = ? FOR UPDATE";
        try (PreparedStatement psLockRes = conn.prepareStatement(lockResSql)) {
            psLockRes.setInt(1, reservationId);
            try (ResultSet rs = psLockRes.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                if (rs.getInt("pharmacy_id") != pharmacyId) {
                    throw new IllegalArgumentException("Reservation does not belong to this pharmacy.");
                }
                if (!ReservationStatus.PENDING.name().equals(rs.getString("status"))) {
                    return false;
                }
            }
        }

        // 2. Load reservation items ordered by medicine_id ascending (deadlock prevention)
        Map<Integer, Integer> requestedQuantities = new TreeMap<>();
        String itemsSql = "SELECT medicine_id, quantity FROM reservation_items "
                + "WHERE reservation_id = ? ORDER BY medicine_id ASC";
        try (PreparedStatement psItems = conn.prepareStatement(itemsSql)) {
            psItems.setInt(1, reservationId);
            try (ResultSet rs = psItems.executeQuery()) {
                while (rs.next()) {
                    requestedQuantities.put(rs.getInt("medicine_id"), rs.getInt("quantity"));
                }
            }
        }
        if (requestedQuantities.isEmpty()) {
            return false;
        }

        // 3. Lock inventory rows in ascending medicine_id order and verify existence + sufficient stock
        String lockInvSql = "SELECT quantity_available FROM inventory "
                + "WHERE pharmacy_id = ? AND medicine_id = ? FOR UPDATE";
        try (PreparedStatement psLockInv = conn.prepareStatement(lockInvSql)) {
            for (Map.Entry<Integer, Integer> entry : requestedQuantities.entrySet()) {
                int medId = entry.getKey();
                int needed = entry.getValue();

                psLockInv.setInt(1, pharmacyId);
                psLockInv.setInt(2, medId);
                try (ResultSet rs = psLockInv.executeQuery()) {
                    if (!rs.next()) {
                        return false; // Medicine missing from this pharmacy's inventory
                    }
                    if (rs.getInt("quantity_available") < needed) {
                        return false; // Insufficient stock
                    }
                }
            }
        }

        // 4. All checks passed — deduct stock and mark reservation APPROVED
        String deductSql = "UPDATE inventory SET quantity_available = quantity_available - ?, updated_at = NOW() "
                + "WHERE pharmacy_id = ? AND medicine_id = ?";
        try (PreparedStatement psDeduct = conn.prepareStatement(deductSql)) {
            for (Map.Entry<Integer, Integer> entry : requestedQuantities.entrySet()) {
                psDeduct.setInt(1, entry.getValue());
                psDeduct.setInt(2, pharmacyId);
                psDeduct.setInt(3, entry.getKey());
                psDeduct.executeUpdate();
            }
        }

        String approveSql = "UPDATE reservations SET status = 'APPROVED', updated_at = NOW() WHERE reservation_id = ?";
        try (PreparedStatement psApprove = conn.prepareStatement(approveSql)) {
            psApprove.setInt(1, reservationId);
            return psApprove.executeUpdate() > 0;
        }
    }

    private Reservation mapReservationHeader(ResultSet rs) throws SQLException {
        Reservation res = new Reservation();
        res.setReservationId(rs.getInt("reservation_id"));
        res.setCustomerId(rs.getInt("customer_id"));
        res.setPharmacyId(rs.getInt("pharmacy_id"));
        res.setStatus(ReservationStatus.valueOf(rs.getString("status")));
        res.setCreatedAt(toUtcLocalDateTime(rs, "created_at"));
        res.setUpdatedAt(toUtcLocalDateTime(rs, "updated_at"));
        return res;
    }

    private void loadItems(Connection conn, Reservation res) throws SQLException {
        String sql = "SELECT item_id, reservation_id, medicine_id, quantity, unit_price "
                + "FROM reservation_items WHERE reservation_id = ? ORDER BY item_id ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, res.getReservationId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal unitPrice = rs.getBigDecimal("unit_price");
                    ReservationItem item = new ReservationItem(
                            rs.getInt("medicine_id"),
                            rs.getInt("quantity"),
                            unitPrice.doubleValue()
                    );
                    item.setItemId(rs.getInt("item_id"));
                    item.setReservationId(rs.getInt("reservation_id"));
                    res.addItem(item);
                }
            }
        }
    }

    private LocalDateTime toUtcLocalDateTime(ResultSet rs, String column) throws SQLException {
        OffsetDateTime odt = rs.getObject(column, OffsetDateTime.class);
        return (odt == null) ? null : odt.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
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
