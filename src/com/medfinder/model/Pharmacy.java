package com.medfinder.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Pharmacy {

    // Attributes
    private int pharmacyId;
    private String pharmacyName;
    private String address;
    private String phoneNumber;
    private String email;
    private String openingHours;
    private ArrayList<Medicine> medicines;
    private ArrayList<Reservation> reservations;

    // Constructor
    public Pharmacy(int pharmacyId, String pharmacyName, String address,
                    String phoneNumber, String email, String openingHours) {
        this.pharmacyId = pharmacyId;
        setPharmacyName(pharmacyName);
        setAddress(address);
        setPhoneNumber(phoneNumber);
        setEmail(email);
        setOpeningHours(openingHours);
        this.medicines = new ArrayList<>();
        this.reservations = new ArrayList<>();
    }

    // Getters (pharmacyId is read-only)
    public int getPharmacyId() {
        return pharmacyId;
    }

    public String getPharmacyName() {
        return pharmacyName;
    }

    public String getAddress() {
        return address;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getEmail() {
        return email;
    }

    public String getOpeningHours() {
        return openingHours;
    }

    // Defensive copies protect internal lists from external modification
    public ArrayList<Medicine> getMedicines() {
        return new ArrayList<>(medicines);
    }

    public ArrayList<Reservation> getReservations() {
        return new ArrayList<>(reservations);
    }

    // Setters with input validation
    public void setPharmacyName(String pharmacyName) {
        if (pharmacyName == null || pharmacyName.trim().isEmpty()) {
            throw new IllegalArgumentException("Pharmacy name cannot be null or blank.");
        }
        this.pharmacyName = pharmacyName.trim();
    }

    public void setAddress(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Address cannot be null or blank.");
        }
        this.address = address.trim();
    }

    public void setPhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Phone number cannot be null or blank.");
        }
        this.phoneNumber = phoneNumber.trim();
    }

    public void setEmail(String email) {
        if (email == null || email.trim().isEmpty() || !email.contains("@")) {
            throw new IllegalArgumentException("Email must be a valid non-empty address containing '@'.");
        }
        this.email = email.trim();
    }

    public void setOpeningHours(String openingHours) {
        if (openingHours == null || openingHours.trim().isEmpty()) {
            throw new IllegalArgumentException("Opening hours cannot be null or blank.");
        }
        this.openingHours = openingHours.trim();
    }

    // ==================== Inventory Management ====================

    // Add a medicine to this pharmacy (prevents null and duplicate medicineId)
    public boolean addMedicine(Medicine medicine) {
        if (medicine == null) {
            System.out.println("Cannot add a null medicine.");
            return false;
        }
        if (findMedicineById(medicine.getMedicineId()) != null) {
            System.out.println("Medicine with ID " + medicine.getMedicineId()
                    + " already exists in " + pharmacyName + ".");
            return false;
        }
        medicines.add(medicine);
        return true;
    }

    // Remove a medicine by its ID
    public boolean removeMedicine(int medicineId) {
        for (int i = 0; i < medicines.size(); i++) {
            if (medicines.get(i).getMedicineId() == medicineId) {
                medicines.remove(i);
                return true;
            }
        }
        System.out.println("Medicine not found with ID: " + medicineId);
        return false;
    }

    // Find a medicine by its ID
    public Medicine findMedicineById(int medicineId) {
        for (Medicine medicine : medicines) {
            if (medicine.getMedicineId() == medicineId) {
                return medicine;
            }
        }
        return null;
    }

    // Search medicines in this pharmacy by name (case-insensitive partial match)
    public ArrayList<Medicine> searchMedicineByName(String name) {
        ArrayList<Medicine> matches = new ArrayList<>();
        if (name == null || name.trim().isEmpty()) {
            return matches;
        }
        String query = name.trim().toLowerCase();
        for (Medicine medicine : medicines) {
            if (medicine.getMedicineName() != null
                    && medicine.getMedicineName().toLowerCase().contains(query)) {
                matches.add(medicine);
            }
        }
        return matches;
    }

    // Update a medicine's price (delegates negative-price validation to Medicine)
    public boolean updateMedicinePrice(int medicineId, double newPrice) {
        Medicine medicine = findMedicineById(medicineId);
        if (medicine == null) {
            System.out.println("Medicine not found with ID: " + medicineId);
            return false;
        }
        medicine.setPrice(newPrice);
        return true;
    }

    // Restock a medicine (delegates positive-amount validation to Medicine)
    public boolean restockMedicine(int medicineId, int amount) {
        Medicine medicine = findMedicineById(medicineId);
        if (medicine == null) {
            System.out.println("Medicine not found with ID: " + medicineId);
            return false;
        }
        return medicine.addStock(amount);
    }

    // ==================== Reservation Management ====================

    // Receive a reservation request (prevents mismatched pharmacyId and duplicates)
    public boolean receiveReservation(Reservation reservation) {
        if (reservation == null) {
            System.out.println("Cannot receive a null reservation.");
            return false;
        }
        if (reservation.getPharmacyId() == 0) {
            reservation.setPharmacyId(this.pharmacyId);
        } else if (reservation.getPharmacyId() != this.pharmacyId) {
            System.out.println("Reservation belongs to a different pharmacy.");
            return false;
        }

        for (Reservation existing : reservations) {
            if (existing == reservation || (reservation.getReservationId() != 0
                    && existing.getReservationId() == reservation.getReservationId())) {
                System.out.println("Duplicate reservation entry rejected.");
                return false;
            }
        }

        reservations.add(reservation);
        return true;
    }

    // Safely approve a pending reservation after validating all items and combined stock
    public boolean approveReservation(int reservationId) {
        Reservation target = findReservationById(reservationId);
        if (target == null) {
            System.out.println("Reservation not found with ID: " + reservationId);
            return false;
        }
        if (target.getPharmacyId() != this.pharmacyId) {
            System.out.println("Reservation " + reservationId + " does not belong to this pharmacy.");
            return false;
        }
        if (!target.isPending()) {
            System.out.println("Reservation " + reservationId + " is not pending.");
            return false;
        }

        List<ReservationItem> items = target.getItems();
        if (items == null || items.isEmpty()) {
            System.out.println("Reservation " + reservationId + " has no items.");
            return false;
        }

        // Step 1: Aggregate total requested quantity per medicineId
        Map<Integer, Integer> requestedQuantities = new HashMap<>();
        try {
            for (ReservationItem item : items) {
                if (item == null || item.getQuantity() <= 0) {
                    System.out.println("Reservation contains an invalid item or quantity.");
                    return false;
                }
                int medId = item.getMedicineId();
                int currentTotal = requestedQuantities.getOrDefault(medId, 0);
                requestedQuantities.put(medId, Math.addExact(currentTotal, item.getQuantity()));
            }
        } catch (ArithmeticException e) {
            System.out.println("Approval failed: total requested quantity exceeds maximum integer limit.");
            return false;
        }

        // Step 2: Verify every requested medicine exists and has enough stock
        for (Map.Entry<Integer, Integer> entry : requestedQuantities.entrySet()) {
            Medicine medicine = findMedicineById(entry.getKey());
            if (medicine == null) {
                System.out.println("Approval failed: medicine ID " + entry.getKey()
                        + " is not stocked by " + pharmacyName + ".");
                return false;
            }
            if (medicine.getQuantityAvailable() < entry.getValue()) {
                System.out.println("Approval failed: insufficient stock for "
                        + medicine.getMedicineName() + " (requested " + entry.getValue()
                        + ", available " + medicine.getQuantityAvailable() + ").");
                return false;
            }
        }

        // Step 3: All checks passed — now reduce stock and update reservation
        for (Map.Entry<Integer, Integer> entry : requestedQuantities.entrySet()) {
            Medicine medicine = findMedicineById(entry.getKey());
            medicine.reduceStock(entry.getValue());
        }

        target.setStatus(ReservationStatus.APPROVED);
        target.setUpdatedAt(LocalDateTime.now());
        System.out.println("Reservation " + reservationId + " approved.");
        return true;
    }

    // Reject a pending reservation
    public boolean rejectReservation(int reservationId) {
        Reservation target = findReservationById(reservationId);
        if (target == null) {
            System.out.println("Reservation not found with ID: " + reservationId);
            return false;
        }
        if (target.getPharmacyId() != this.pharmacyId) {
            System.out.println("Reservation " + reservationId + " does not belong to this pharmacy.");
            return false;
        }
        if (!target.isPending()) {
            System.out.println("Reservation " + reservationId + " is not pending.");
            return false;
        }

        target.setStatus(ReservationStatus.REJECTED);
        target.setUpdatedAt(LocalDateTime.now());
        System.out.println("Reservation " + reservationId + " rejected.");
        return true;
    }

    private Reservation findReservationById(int reservationId) {
        for (Reservation reservation : reservations) {
            if (reservation.getReservationId() == reservationId) {
                return reservation;
            }
        }
        return null;
    }

    // ==================== Display Methods ====================

    public void displayPharmacyInfo() {
        System.out.println("Pharmacy ID: " + pharmacyId);
        System.out.println("Name: " + pharmacyName);
        System.out.println("Address: " + address);
        System.out.println("Phone: " + phoneNumber);
        System.out.println("Email: " + email);
        System.out.println("Opening Hours: " + openingHours);
        System.out.println("Medicines in Catalog: " + medicines.size());
        System.out.println("Total Reservations: " + reservations.size());
    }

    public void displayInventory() {
        if (medicines.isEmpty()) {
            System.out.println("No medicines in inventory for " + pharmacyName + ".");
            return;
        }
        System.out.println("\n===== " + pharmacyName.toUpperCase() + " INVENTORY =====");
        for (Medicine medicine : medicines) {
            medicine.displayMedicineInfo();
            System.out.println("----------------------------------");
        }
    }
}
