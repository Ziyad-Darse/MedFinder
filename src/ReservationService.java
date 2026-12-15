import java.sql.SQLException;
import java.util.List;

public class ReservationService {

    private final ReservationRepository repository = new ReservationRepository();

    // Customer creates a reservation for one pharmacy with one or more items
    public Reservation createReservation(int customerId, int pharmacyId,
                                         List<ReservationItem> items) throws SQLException {
        if (customerId <= 0) {
            throw new IllegalArgumentException("Invalid customer id");
        }
        if (pharmacyId <= 0) {
            throw new IllegalArgumentException("Invalid pharmacy id");
        }
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("A reservation needs at least one medicine");
        }
        for (ReservationItem item : items) {
            if (item.getMedicineId() <= 0) {
                throw new IllegalArgumentException("Invalid medicine id");
            }
            if (item.getQuantity() <= 0) {
                throw new IllegalArgumentException("Quantity must be at least 1");
            }
            if (item.getPrice() < 0) {
                throw new IllegalArgumentException("Price cannot be negative");
            }
        }

        Reservation reservation = new Reservation(customerId, pharmacyId);
        for (ReservationItem item : items) {
            reservation.addItem(item);
        }

        repository.save(reservation);
        return reservation;
    }

    // Pharmacy approves a pending reservation
    public void approveReservation(int reservationId) throws SQLException {
        Reservation r = getExistingReservation(reservationId);
        if (r.getStatus() != ReservationStatus.PENDING) {
            throw new IllegalStateException(
                    "Only a pending reservation can be approved (current: " + r.getStatus() + ")");
        }
        repository.updateStatus(reservationId, ReservationStatus.APPROVED);
    }

    // Pharmacy rejects a pending reservation
    public void rejectReservation(int reservationId) throws SQLException {
        Reservation r = getExistingReservation(reservationId);
        if (r.getStatus() != ReservationStatus.PENDING) {
            throw new IllegalStateException(
                    "Only a pending reservation can be rejected (current: " + r.getStatus() + ")");
        }
        repository.updateStatus(reservationId, ReservationStatus.REJECTED);
    }

    // Customer cancels a pending or approved reservation
    public void cancelReservation(int reservationId) throws SQLException {
        Reservation r = getExistingReservation(reservationId);
        if (r.getStatus() != ReservationStatus.PENDING
                && r.getStatus() != ReservationStatus.APPROVED) {
            throw new IllegalStateException(
                    "This reservation cannot be cancelled (current: " + r.getStatus() + ")");
        }
        repository.updateStatus(reservationId, ReservationStatus.CANCELLED);
    }

    // All reservations of one customer, newest first
    public List<Reservation> getReservationHistory(int customerId) throws SQLException {
        if (customerId <= 0) {
            throw new IllegalArgumentException("Invalid customer id");
        }
        return repository.findByCustomerId(customerId);
    }

    public Reservation getReservationById(int reservationId) throws SQLException {
        return getExistingReservation(reservationId);
    }

    // Total price of a reservation (sum of all its items)
    public double getReservationTotal(int reservationId) throws SQLException {
        Reservation r = getExistingReservation(reservationId);
        double total = 0;
        for (ReservationItem item : r.getItems()) {
            total += item.getTotalPrice();
        }
        return total;
    }

    // ---------- helper ----------

    private Reservation getExistingReservation(int reservationId) throws SQLException {
        Reservation r = repository.findById(reservationId);
        if (r == null) {
            throw new IllegalArgumentException("Reservation " + reservationId + " not found");
        }
        return r;
    }
}