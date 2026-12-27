package com.medfinder.test;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.model.Customer;
import com.medfinder.model.Medicine;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import com.medfinder.model.ReservationStatus;
import com.medfinder.model.User;
import com.medfinder.repository.CustomerRepository;
import com.medfinder.repository.InventoryRepository;
import com.medfinder.repository.MedicineRepository;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.repository.ReservationRepository;
import com.medfinder.repository.UserRepository;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DatabaseIntegrationTest {

    private static int passedTests = 0;
    private static int failedTests = 0;

    public static void main(String[] args) {
        System.setProperty(DatabaseConnection.TEST_DATABASE_MODE_PROPERTY, "true");
        try (Connection connection = DatabaseConnection.getConnection()) {
            if (!connection.isValid(2)) {
                throw new SQLException("The isolated test database did not pass its connectivity check.");
            }
        } catch (SQLException | IllegalStateException e) {
            System.err.println(
                    "Cannot start database integration tests without the verified local test database. "
                    + "See README.md for setup instructions.");
            System.exit(1);
            return;
        }

        System.out.println("==================================================");
        System.out.println("   MEDFINDER STAGE 4 DATABASE INTEGRATION TEST");
        System.out.println("==================================================");

        String runId = "it_" + System.currentTimeMillis();

        UserRepository userRepo = new UserRepository();
        CustomerRepository customerRepo = new CustomerRepository();
        PharmacyRepository pharmacyRepo = new PharmacyRepository();
        MedicineRepository medicineRepo = new MedicineRepository();
        InventoryRepository inventoryRepo = new InventoryRepository();
        ReservationRepository reservationRepo = new ReservationRepository();

        // Track every inserted ID for dependency-safe cleanup
        List<Integer> reservationIds = new ArrayList<>();
        List<Integer> pharmacyIds = new ArrayList<>();
        List<Integer> medicineIds = new ArrayList<>();
        List<Integer> userIds = new ArrayList<>();
        Integer customerUserId = null;

        try {
            // 1. Register a customer
            String custUsername = "cust_" + runId;
            String custEmail = "cust_" + runId + "@example.com";
            String custSecret = "CustTest#2026";
            Customer customer = customerRepo.createCustomer(
                    custUsername, custEmail, custSecret,
                    "+251-91-555-0100", "Bole Subcity, Addis Ababa");
            customerUserId = customer.getUserId();
            userIds.add(customerUserId);

            check("1. Customer registered with positive ID", customerUserId > 0);
            checkEquals("1. Customer role is CUSTOMER", "CUSTOMER", customer.getRole());

            // 2. Register two pharmacies
            String pharm1Username = "pharm1_" + runId;
            String pharm2Username = "pharm2_" + runId;
            Pharmacy pharm1 = pharmacyRepo.createPharmacy(
                    pharm1Username, "p1_" + runId + "@example.com", "PharmTest#1",
                    "City Care " + runId, "12 Bole Road", "+251-11-555-0101",
                    "contact1_" + runId + "@citycare.com", "08:00 - 22:00");
            pharmacyIds.add(pharm1.getPharmacyId());
            User p1Owner = userRepo.findByUsername(pharm1Username);
            if (p1Owner != null) {
                userIds.add(p1Owner.getUserId());
            }

            Pharmacy pharm2 = pharmacyRepo.createPharmacy(
                    pharm2Username, "p2_" + runId + "@example.com", "PharmTest#2",
                    "Green Cross " + runId, "45 Piazza Ave", "+251-11-555-0202",
                    "contact2_" + runId + "@greencross.com", "09:00 - 21:00");
            pharmacyIds.add(pharm2.getPharmacyId());
            User p2Owner = userRepo.findByUsername(pharm2Username);
            if (p2Owner != null) {
                userIds.add(p2Owner.getUserId());
            }

            check("2. Two pharmacies registered with distinct IDs",
                    pharm1.getPharmacyId() > 0 && pharm2.getPharmacyId() > 0
                    && pharm1.getPharmacyId() != pharm2.getPharmacyId());

            // 3. Create shared medicine catalog entries
            String targetMedName = "Paracetamol_" + runId;
            String secondMedName = "Amoxicillin_" + runId;
            Medicine med1 = medicineRepo.createMedicine(
                    targetMedName, "500mg tablets", "Painkiller", "Julphar");
            medicineIds.add(med1.getMedicineId());
            Medicine med2 = medicineRepo.createMedicine(
                    secondMedName, "500mg capsules", "Antibiotic", "Cadila");
            medicineIds.add(med2.getMedicineId());

            check("3. Shared catalog medicines created",
                    med1.getMedicineId() > 0 && med2.getMedicineId() > 0);

            // 4. Add the same medicine to both pharmacies with different prices and stock levels
            check("4. Add med1 to Pharmacy 1 (price 35.50, qty 50)",
                    inventoryRepo.addInventory(pharm1.getPharmacyId(), med1.getMedicineId(), 35.50, 50));
            check("4. Add med1 to Pharmacy 2 (price 28.00, qty 20)",
                    inventoryRepo.addInventory(pharm2.getPharmacyId(), med1.getMedicineId(), 28.00, 20));
            check("4. Add med2 to Pharmacy 2 (price 115.00, qty 10)",
                    inventoryRepo.addInventory(pharm2.getPharmacyId(), med2.getMedicineId(), 115.00, 10));

            // 5. Search available medicines across pharmacies and verify price ordering
            ArrayList<Pharmacy> matchedPharmacies = new ArrayList<>();
            ArrayList<Medicine> matchedMedicines = inventoryRepo.searchAvailableAcrossPharmacies(
                    targetMedName, true, matchedPharmacies);

            checkEquals("5. Price comparison returns 2 pharmacies", 2, matchedMedicines.size());
            if (matchedMedicines.size() == 2) {
                checkEquals("5. Cheapest pharmacy first",
                        pharm2.getPharmacyName(), matchedPharmacies.get(0).getPharmacyName());
                checkEquals("5. Cheapest price is 28.00", 28.00, matchedMedicines.get(0).getPrice());
                checkEquals("5. Second pharmacy is City Care",
                        pharm1.getPharmacyName(), matchedPharmacies.get(1).getPharmacyName());
                checkEquals("5. Second price is 35.50", 35.50, matchedMedicines.get(1).getPrice());
            }

            // 6 & 7. Create a customer reservation at Pharmacy 2 and verify historical price snapshot
            Reservation res1 = reservationRepo.createReservation(
                    customerUserId,
                    pharm2.getPharmacyId(),
                    Arrays.asList(
                            new ReservationItem(med1.getMedicineId(), 2, 0.0),
                            new ReservationItem(med1.getMedicineId(), 3, 0.0), // merged to 5
                            new ReservationItem(med2.getMedicineId(), 2, 0.0)
                    ));
            reservationIds.add(res1.getReservationId());

            check("6. Reservation 1 created with ID > 0", res1.getReservationId() > 0);
            checkEquals("7. Duplicate med1 lines merged into 2 items", 2, res1.getItems().size());
            checkEquals("7. med1 quantity merged to 5", 5, res1.getItems().get(0).getQuantity());
            checkEquals("7. med1 unit_price snapshotted at 28.00", 28.00, res1.getItems().get(0).getPrice());
            checkEquals("7. med2 unit_price snapshotted at 115.00", 115.00, res1.getItems().get(1).getPrice());

            // 8. Change pharmacy's inventory price and verify reservation snapshot remains unchanged
            check("8. Update Pharmacy 2 med1 price to 42.00",
                    inventoryRepo.updatePrice(pharm2.getPharmacyId(), med1.getMedicineId(), 42.00));
            Reservation reloadedRes1 = reservationRepo.findById(res1.getReservationId());
            checkEquals("8. Reservation 1 med1 price snapshot remains 28.00",
                    28.00, reloadedRes1.getItems().get(0).getPrice());

            // 9. Approve reservation 1 and verify stock deductions
            check("9. Approve reservation 1",
                    reservationRepo.approveReservation(res1.getReservationId(), pharm2.getPharmacyId()));
            checkEquals("9. Reservation 1 status is APPROVED",
                    ReservationStatus.APPROVED, reservationRepo.findById(res1.getReservationId()).getStatus());
            checkEquals("9. med1 stock deducted (20 - 5 = 15)",
                    15, inventoryRepo.findInventoryItem(pharm2.getPharmacyId(), med1.getMedicineId()).getQuantityAvailable());
            checkEquals("9. med2 stock deducted (10 - 2 = 8)",
                    8, inventoryRepo.findInventoryItem(pharm2.getPharmacyId(), med2.getMedicineId()).getQuantityAvailable());

            // 10. Create another reservation with insufficient stock and verify approval fails cleanly
            Reservation resOver = reservationRepo.createReservation(
                    customerUserId,
                    pharm2.getPharmacyId(),
                    Arrays.asList(
                            new ReservationItem(med2.getMedicineId(), 2, 0.0),  // valid (8 left)
                            new ReservationItem(med1.getMedicineId(), 50, 0.0)  // exceeds 15 left
                    ));
            reservationIds.add(resOver.getReservationId());

            check("10. Over-stock reservation approval fails",
                    !reservationRepo.approveReservation(resOver.getReservationId(), pharm2.getPharmacyId()));
            checkEquals("10. Over-stock reservation remains PENDING",
                    ReservationStatus.PENDING, reservationRepo.findById(resOver.getReservationId()).getStatus());
            checkEquals("10. med2 stock unchanged (still 8)",
                    8, inventoryRepo.findInventoryItem(pharm2.getPharmacyId(), med2.getMedicineId()).getQuantityAvailable());
            checkEquals("10. med1 stock unchanged (still 15)",
                    15, inventoryRepo.findInventoryItem(pharm2.getPharmacyId(), med1.getMedicineId()).getQuantityAvailable());

            // 11. Reject resOver, and create + cancel a separate pending reservation
            check("11. Reject pending over-stock reservation",
                    reservationRepo.rejectReservation(resOver.getReservationId(), pharm2.getPharmacyId()));
            checkEquals("11. Rejected status persisted",
                    ReservationStatus.REJECTED, reservationRepo.findById(resOver.getReservationId()).getStatus());

            Reservation resCancel = reservationRepo.createReservation(
                    customerUserId,
                    pharm1.getPharmacyId(),
                    Arrays.asList(new ReservationItem(med1.getMedicineId(), 1, 0.0)));
            reservationIds.add(resCancel.getReservationId());

            check("11. Customer cancels pending reservation",
                    reservationRepo.cancelReservation(resCancel.getReservationId(), customerUserId));
            checkEquals("11. Cancelled status persisted",
                    ReservationStatus.CANCELLED, reservationRepo.findById(resCancel.getReservationId()).getStatus());

            // 12. Verify authentication using registered customer credentials
            User authSuccess = userRepo.authenticate(custUsername, custSecret);
            User authEmailSuccess = userRepo.authenticate(custEmail, custSecret);
            User authWrong = userRepo.authenticate(custUsername, "WrongPassword!");

            check("12. Authenticate by username succeeds",
                    authSuccess != null && authSuccess.getUserId() == customerUserId);
            check("12. Authenticate by email succeeds",
                    authEmailSuccess != null && authEmailSuccess.getUserId() == customerUserId);
            check("12. Authenticate with wrong password fails", authWrong == null);

        } catch (Exception e) {
            failedTests++;
            System.out.println("[ERROR] Unexpected exception during integration test: "
                    + e.getClass().getSimpleName() + " - " + e.getMessage());
        } finally {
            // Dependency-safe cleanup of ONLY this test run's tracked records
            cleanupTestRecords(reservationIds, pharmacyIds, medicineIds, customerUserId, userIds);
            verifyCleanup(reservationIds, pharmacyIds, medicineIds, userIds);
        }

        int total = passedTests + failedTests;
        System.out.println("\n==================================================");
        System.out.println("   STAGE 4 INTEGRATION TEST SUMMARY");
        System.out.println("==================================================");
        System.out.println("Total tests:  " + total);
        System.out.println("Passed tests: " + passedTests);
        System.out.println("Failed tests: " + failedTests);

        if (failedTests > 0) {
            System.out.println("STATUS: DATABASE INTEGRATION TESTS FAILED");
            System.out.println("==================================================");
            System.exit(1);
        }

        System.out.println("STATUS: ALL DATABASE INTEGRATION TESTS PASSED");
        System.out.println("==================================================");
    }

    private static void cleanupTestRecords(List<Integer> reservationIds,
                                           List<Integer> pharmacyIds,
                                           List<Integer> medicineIds,
                                           Integer customerUserId,
                                           List<Integer> userIds) {
        System.out.println("\n--- Cleaning up tracked test records ---");
        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                for (int resId : reservationIds) {
                    executeDelete(conn, "DELETE FROM reservation_items WHERE reservation_id = ?", resId);
                    executeDelete(conn, "DELETE FROM reservations WHERE reservation_id = ?", resId);
                }
                for (int pharmId : pharmacyIds) {
                    executeDelete(conn, "DELETE FROM inventory WHERE pharmacy_id = ?", pharmId);
                }
                for (int medId : medicineIds) {
                    executeDelete(conn, "DELETE FROM medicines WHERE medicine_id = ?", medId);
                }
                for (int pharmId : pharmacyIds) {
                    executeDelete(conn, "DELETE FROM pharmacies WHERE pharmacy_id = ?", pharmId);
                }
                if (customerUserId != null) {
                    executeDelete(conn, "DELETE FROM customer_profiles WHERE user_id = ?", customerUserId);
                }
                for (int uId : userIds) {
                    executeDelete(conn, "DELETE FROM users WHERE user_id = ?", uId);
                }
                conn.commit();
                System.out.println("Cleanup committed successfully.");
            } catch (SQLException e) {
                conn.rollback();
                failedTests++;
                System.out.println("[ERROR] Cleanup failed and rolled back: " + e.getMessage());
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            failedTests++;
            System.out.println("[ERROR] Cleanup connection failed: " + e.getMessage());
        }
    }

    private static void verifyCleanup(List<Integer> reservationIds,
                                      List<Integer> pharmacyIds,
                                      List<Integer> medicineIds,
                                      List<Integer> userIds) {
        try (Connection conn = DatabaseConnection.getConnection()) {
            int remainingRes = countTracked(conn, "reservations", "reservation_id", reservationIds);
            int remainingPharm = countTracked(conn, "pharmacies", "pharmacy_id", pharmacyIds);
            int remainingMed = countTracked(conn, "medicines", "medicine_id", medicineIds);
            int remainingUsers = countTracked(conn, "users", "user_id", userIds);

            check("Cleanup: 0 tracked reservations remain", remainingRes == 0);
            check("Cleanup: 0 tracked pharmacies remain", remainingPharm == 0);
            check("Cleanup: 0 tracked medicines remain", remainingMed == 0);
            check("Cleanup: 0 tracked users remain", remainingUsers == 0);
        } catch (SQLException e) {
            failedTests++;
            System.out.println("[ERROR] Cleanup verification failed: " + e.getMessage());
        }
    }

    private static void executeDelete(Connection conn, String sql, int id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private static int countTracked(Connection conn, String table, String idCol, List<Integer> ids) throws SQLException {
        if (ids.isEmpty()) {
            return 0;
        }
        int total = 0;
        String sql = "SELECT COUNT(*) FROM " + table + " WHERE " + idCol + " = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int id : ids) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        total += rs.getInt(1);
                    }
                }
            }
        }
        return total;
    }

    private static void check(String label, boolean condition) {
        if (condition) {
            passedTests++;
            System.out.println("[PASS] " + label);
        } else {
            failedTests++;
            System.out.println("[FAIL] " + label);
        }
    }

    private static void checkEquals(String label, Object expected, Object actual) {
        boolean equal = (expected == null) ? (actual == null) : expected.equals(actual);
        if (equal) {
            passedTests++;
            System.out.println("[PASS] " + label + " (Expected: " + expected + ", Actual: " + actual + ")");
        } else {
            failedTests++;
            System.out.println("[FAIL] " + label + " (Expected: " + expected + ", Actual: " + actual + ")");
        }
    }
}
