package com.medfinder.service;

import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import com.medfinder.model.ReservationStatus;
import com.medfinder.repository.CustomerRepository;
import com.medfinder.repository.InventoryRepository;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.repository.ReservationRepository;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ReservationService {

    public static final int MAX_RESERVATION_ITEMS = 50;

    private final ReservationRepository reservationRepository;
    private final CustomerRepository customerRepository;
    private final PharmacyRepository pharmacyRepository;
    private final InventoryRepository inventoryRepository;

    public ReservationService() {
        this(new ReservationRepository(), new CustomerRepository(),
                new PharmacyRepository(), new InventoryRepository());
    }

    public ReservationService(ReservationRepository reservationRepository,
                              CustomerRepository customerRepository,
                              PharmacyRepository pharmacyRepository,
                              InventoryRepository inventoryRepository) {
        if (reservationRepository == null) {
            throw new IllegalArgumentException("ReservationRepository cannot be null.");
        }
        if (customerRepository == null) {
            throw new IllegalArgumentException("CustomerRepository cannot be null.");
        }
        if (pharmacyRepository == null) {
            throw new IllegalArgumentException("PharmacyRepository cannot be null.");
        }
        if (inventoryRepository == null) {
            throw new IllegalArgumentException("InventoryRepository cannot be null.");
        }
        this.reservationRepository = reservationRepository;
        this.customerRepository = customerRepository;
        this.pharmacyRepository = pharmacyRepository;
        this.inventoryRepository = inventoryRepository;
    }

    /**
     * Validates reservation request inputs, confirms customer and pharmacy exist,
     * and delegates atomic creation (including duplicate merging and price snapshot) to ReservationRepository.
     */
    public Reservation createReservation(int customerId, int pharmacyId,
                                         List<ReservationItem> items) throws SQLException {
        validatePositiveId(customerId, "Customer ID");
        validatePositiveId(pharmacyId, "Pharmacy ID");
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Reservation must include at least one item.");
        }
        if (items.size() > MAX_RESERVATION_ITEMS) {
            throw new IllegalArgumentException(
                    "Reservation cannot contain more than " + MAX_RESERVATION_ITEMS + " items.");
        }
        Map<Integer, Integer> combinedQuantities = new HashMap<>();
        for (ReservationItem item : items) {
            if (item == null) {
                throw new IllegalArgumentException("Reservation item cannot be null.");
            }
            validatePositiveId(item.getMedicineId(), "Medicine ID");
            if (item.getQuantity() <= 0) {
                throw new IllegalArgumentException("Reservation item quantity must be greater than 0.");
            }
            int medId = item.getMedicineId();
            int current = combinedQuantities.getOrDefault(medId, 0);
            try {
                combinedQuantities.put(medId, Math.addExact(current, item.getQuantity()));
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("Combined reservation quantity exceeds the allowed limit.", e);
            }
        }

        if (customerRepository.findByUserId(customerId) == null) {
            throw new IllegalArgumentException("Customer not found with ID: " + customerId);
        }
        if (pharmacyRepository.findById(pharmacyId) == null) {
            throw new IllegalArgumentException("Pharmacy not found with ID: " + pharmacyId);
        }

        return reservationRepository.createReservation(customerId, pharmacyId, items);
    }

    /**
     * Retrieves a reservation by ID, or returns null if not found.
     */
    public Reservation getReservationById(int reservationId) throws SQLException {
        validatePositiveId(reservationId, "Reservation ID");
        return reservationRepository.findById(reservationId);
    }

    /**
     * Lists all reservations belonging to a customer.
     */
    public ArrayList<Reservation> getCustomerReservations(int customerId) throws SQLException {
        validatePositiveId(customerId, "Customer ID");
        return reservationRepository.findByCustomerId(customerId);
    }

    /**
     * Lists all reservations belonging to a pharmacy.
     */
    public ArrayList<Reservation> getPharmacyReservations(int pharmacyId) throws SQLException {
        validatePositiveId(pharmacyId, "Pharmacy ID");
        return reservationRepository.findByPharmacyId(pharmacyId);
    }

    /**
     * Lists reservations belonging to a pharmacy, optionally filtered by status.
     */
    public ArrayList<Reservation> getPharmacyReservations(int pharmacyId,
                                                          ReservationStatus status) throws SQLException {
        validatePositiveId(pharmacyId, "Pharmacy ID");
        return reservationRepository.findByPharmacyId(pharmacyId, status);
    }

    /**
     * Cancels a PENDING reservation on behalf of the owning customer.
     */
    public boolean cancelReservation(int reservationId, int customerId) throws SQLException {
        validatePositiveId(reservationId, "Reservation ID");
        validatePositiveId(customerId, "Customer ID");
        return reservationRepository.cancelReservation(reservationId, customerId);
    }

    /**
     * Atomically approves a PENDING reservation on behalf of the owning pharmacy.
     */
    public boolean approveReservation(int reservationId, int pharmacyId) throws SQLException {
        validatePositiveId(reservationId, "Reservation ID");
        validatePositiveId(pharmacyId, "Pharmacy ID");
        return reservationRepository.approveReservation(reservationId, pharmacyId);
    }

    /**
     * Rejects a PENDING reservation on behalf of the owning pharmacy.
     */
    public boolean rejectReservation(int reservationId, int pharmacyId) throws SQLException {
        validatePositiveId(reservationId, "Reservation ID");
        validatePositiveId(pharmacyId, "Pharmacy ID");
        return reservationRepository.rejectReservation(reservationId, pharmacyId);
    }

    private void validatePositiveId(int id, String fieldName) {
        if (id <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive.");
        }
    }
}
