import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class ReservationRepository {

    // Saves a reservation and all its items together.
    // If anything fails, nothing is saved (transaction).
    public int save(Reservation reservation) throws SQLException {
        String insertReservation =
                "INSERT INTO reservations (customer_id, pharmacy_id, status) VALUES (?, ?, ?)";
        String insertItem =
                "INSERT INTO reservation_items (reservation_id, medicine_id, quantity, price) "
                + "VALUES (?, ?, ?, ?)";

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int reservationId;

                try (PreparedStatement ps = conn.prepareStatement(
                        insertReservation, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, reservation.getCustomerId());
                    ps.setInt(2, reservation.getPharmacyId());
                    ps.setString(3, reservation.getStatus().name());
                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("No reservation id returned");
                        }
                        reservationId = keys.getInt(1);
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(insertItem)) {
                    for (ReservationItem item : reservation.getItems()) {
                        ps.setInt(1, reservationId);
                        ps.setInt(2, item.getMedicineId());
                        ps.setInt(3, item.getQuantity());
                        ps.setDouble(4, item.getPrice());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }

                conn.commit();
                reservation.setReservationId(reservationId);
                return reservationId;

            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public Reservation findById(int reservationId) throws SQLException {
        String sql = "SELECT * FROM reservations WHERE reservation_id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, reservationId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Reservation r = mapReservation(rs);
                    r.setItems(loadItems(conn, reservationId));
                    return r;
                }
            }
        }
        return null; // not found
    }

    public List<Reservation> findByCustomerId(int customerId) throws SQLException {
        String sql = "SELECT * FROM reservations WHERE customer_id = ? ORDER BY created_at DESC";
        List<Reservation> result = new ArrayList<>();

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, customerId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Reservation r = mapReservation(rs);
                    r.setItems(loadItems(conn, r.getReservationId()));
                    result.add(r);
                }
            }
        }
        return result;
    }

    // Returns true if a row was updated
    public boolean updateStatus(int reservationId, ReservationStatus status) throws SQLException {
        String sql = "UPDATE reservations SET status = ? WHERE reservation_id = ?";

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setInt(2, reservationId);
            return ps.executeUpdate() > 0;
        }
    }

    // ---------- helpers ----------

    private List<ReservationItem> loadItems(Connection conn, int reservationId) throws SQLException {
        String sql = "SELECT * FROM reservation_items WHERE reservation_id = ?";
        List<ReservationItem> items = new ArrayList<>();

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, reservationId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ReservationItem item = new ReservationItem();
                    item.setItemId(rs.getInt("item_id"));
                    item.setReservationId(rs.getInt("reservation_id"));
                    item.setMedicineId(rs.getInt("medicine_id"));
                    item.setQuantity(rs.getInt("quantity"));
                    item.setPrice(rs.getDouble("price"));
                    items.add(item);
                }
            }
        }
        return items;
    }

    private Reservation mapReservation(ResultSet rs) throws SQLException {
        Reservation r = new Reservation();
        r.setReservationId(rs.getInt("reservation_id"));
        r.setCustomerId(rs.getInt("customer_id"));
        r.setPharmacyId(rs.getInt("pharmacy_id"));
        r.setStatus(ReservationStatus.valueOf(rs.getString("status")));

        Timestamp created = rs.getTimestamp("created_at");
        Timestamp updated = rs.getTimestamp("updated_at");
        if (created != null) r.setCreatedAt(created.toLocalDateTime());
        if (updated != null) r.setUpdatedAt(updated.toLocalDateTime());
        return r;
    }
}