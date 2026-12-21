package com.medfinder.test;

import com.medfinder.model.Customer;
import com.medfinder.model.Medicine;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import com.medfinder.model.ReservationStatus;
import com.medfinder.service.Search;
import java.util.ArrayList;

public class Main {

    private static int passedTests = 0;
    private static int failedTests = 0;

    public static void main(String[] args) {
        System.out.println("==================================================");
        System.out.println("        MEDFINDER INTEGRATION TEST SUITE");
        System.out.println("==================================================");

        // --------------------------------------------------
        // 1. Setup Pharmacies and Medicine Inventories
        // --------------------------------------------------
        printSection("1. SETUP PHARMACIES & MEDICINES");

        Pharmacy cityPharmacy = new Pharmacy(
                101,
                "City Care Pharmacy",
                "12 Bole Road, Addis Ababa",
                "+251-11-555-0101",
                "contact@citycare.com",
                "08:00 - 22:00"
        );

        Pharmacy greenPharmacy = new Pharmacy(
                102,
                "Green Cross Pharmacy",
                "45 Piazza Avenue, Addis Ababa",
                "+251-11-555-0202",
                "info@greencross.com",
                "09:00 - 21:00"
        );

        // Same medicine ("Paracetamol") in both pharmacies at different prices & quantities
        cityPharmacy.addMedicine(new Medicine(
                1, "Paracetamol", "500mg pain reliever tablets",
                "Painkiller", "Julphar", 35.50, 50
        ));
        cityPharmacy.addMedicine(new Medicine(
                2, "Paracetamol Syrup", "120mg/5ml pediatric suspension",
                "Painkiller", "Epharm", 85.00, 15
        ));
        // Out-of-stock medicine in City Care Pharmacy
        cityPharmacy.addMedicine(new Medicine(
                3, "Amoxicillin", "500mg antibiotic capsules",
                "Antibiotic", "Cadila", 120.00, 0
        ));

        // Green Cross stocks Paracetamol cheaper, plus an antibiotic in stock
        greenPharmacy.addMedicine(new Medicine(
                1, "Paracetamol", "500mg pain reliever tablets",
                "Painkiller", "Julphar", 28.00, 20
        ));
        greenPharmacy.addMedicine(new Medicine(
                4, "Amoxicillin", "500mg antibiotic capsules",
                "Antibiotic", "Cadila", 115.00, 12
        ));
        // Out-of-stock Paracetamol variant in Green Cross
        greenPharmacy.addMedicine(new Medicine(
                5, "Paracetamol Extra", "500mg + caffeine tablets",
                "Painkiller", "GSK", 20.00, 0
        ));

        ArrayList<Pharmacy> pharmacies = new ArrayList<>();
        pharmacies.add(cityPharmacy);
        pharmacies.add(greenPharmacy);

        cityPharmacy.displayPharmacyInfo();
        System.out.println();
        greenPharmacy.displayPharmacyInfo();

        // --------------------------------------------------
        // 2. Customer & Inherited User Functionality
        // --------------------------------------------------
        printSection("2. CUSTOMER & INHERITED USER FUNCTIONALITY");

        Customer customer = new Customer(
                1,
                "ziyad_darse",
                "ziyad@example.com",
                "Pass@123",
                "+251-91-123-4567",
                "Bole Subcity, Addis Ababa"
        );

        printCheck("Customer role set by super()", "CUSTOMER", customer.getRole());
        printCheck("Login with wrong password", false, customer.login("ziyad_darse", "wrong"));
        printCheck("Login with correct credentials", true, customer.login("ziyad_darse", "Pass@123"));

        customer.updateProfile("ziyad_d", "ziyad.d@example.com");
        printCheck("Updated username", "ziyad_d", customer.getUsername());
        printCheck("Updated email", "ziyad.d@example.com", customer.getEmail());

        System.out.println("\n-- Overridden displayUserInfo() --");
        customer.displayUserInfo();
        customer.logout();

        // --------------------------------------------------
        // 3. Search Across Pharmacies (Partial Name, Category, Price Comparison)
        // --------------------------------------------------
        printSection("3. SEARCH & PRICE COMPARISON");

        Search search = new Search();

        // Partial name search ("para" should match Paracetamol, Paracetamol Syrup, Paracetamol Extra)
        ArrayList<Medicine> partialResults = search.searchAcrossPharmaciesByName("para", pharmacies);
        printCheck("Partial name search 'para' count", 4, partialResults.size());
        search.displayPharmacySearchResults();

        // Category search ("Antibiotic")
        ArrayList<Medicine> categoryResults = search.searchAcrossPharmaciesByCategory("Antibiotic", pharmacies);
        printCheck("Category search 'Antibiotic' count", 2, categoryResults.size());
        search.displayPharmacySearchResults();

        // Price comparison for exact name "  paracetamol  "
        // Should exclude Paracetamol Syrup, Paracetamol Extra, and out-of-stock items,
        // and sort Green Cross (28.0) before City Care (35.5)
        ArrayList<Medicine> compared = search.comparePricesAcrossPharmacies("  paracetamol  ", pharmacies);
        ArrayList<Pharmacy> comparedPharmacies = search.getMatchedPharmacies();

        printCheck("Exact price comparison count (in-stock only)", 2, compared.size());
        if (compared.size() == 2) {
            printCheck("Cheapest pharmacy", "Green Cross Pharmacy", comparedPharmacies.get(0).getPharmacyName());
            printCheck("Cheapest price", 28.00, compared.get(0).getPrice());
            printCheck("Second pharmacy", "City Care Pharmacy", comparedPharmacies.get(1).getPharmacyName());
            printCheck("Second price", 35.50, compared.get(1).getPrice());
        }

        // --------------------------------------------------
        // 4. Reservation Approval & Stock Reduction
        // --------------------------------------------------
        printSection("4. RESERVATION APPROVAL & STOCK REDUCTION");

        int initialStock = greenPharmacy.findMedicineById(1).getQuantityAvailable();
        Reservation res1 = new Reservation(customer.getUserId(), greenPharmacy.getPharmacyId());
        res1.setReservationId(1001);
        res1.addItem(new ReservationItem(1, 5, 28.00));

        printCheck("Customer adds reservation 1001", true, customer.addReservation(res1));
        printCheck("Green Cross receives reservation 1001", true, greenPharmacy.receiveReservation(res1));
        printCheck("Initial status", ReservationStatus.PENDING, res1.getStatus());

        printCheck("Approve reservation 1001", true, greenPharmacy.approveReservation(1001));
        printCheck("Status after approval", ReservationStatus.APPROVED, res1.getStatus());
        printCheck("Stock after approval (20 - 5)", initialStock - 5,
                greenPharmacy.findMedicineById(1).getQuantityAvailable());

        // --------------------------------------------------
        // 5. Insufficient Stock Reservation (Must Fail Safely)
        // --------------------------------------------------
        printSection("5. INSUFFICIENT STOCK APPROVAL FAILURE");

        int stockBeforeFailedApproval = greenPharmacy.findMedicineById(1).getQuantityAvailable();
        Reservation res2 = new Reservation(customer.getUserId(), greenPharmacy.getPharmacyId());
        res2.setReservationId(1002);
        res2.addItem(new ReservationItem(1, 100, 28.00)); // Requests 100, only 15 left

        printCheck("Customer adds reservation 1002", true, customer.addReservation(res2));
        printCheck("Green Cross receives reservation 1002", true, greenPharmacy.receiveReservation(res2));

        printCheck("Approve over-stock reservation 1002", false, greenPharmacy.approveReservation(1002));
        printCheck("Status remains PENDING", ReservationStatus.PENDING, res2.getStatus());
        printCheck("Stock remains unchanged", stockBeforeFailedApproval,
                greenPharmacy.findMedicineById(1).getQuantityAvailable());

        // --------------------------------------------------
        // 6. Pharmacy Rejection & Customer Cancellation
        // --------------------------------------------------
        printSection("6. REJECTION & CUSTOMER CANCELLATION");

        // Reject reservation 1002
        printCheck("Pharmacy rejects reservation 1002", true, greenPharmacy.rejectReservation(1002));
        printCheck("Status after rejection", ReservationStatus.REJECTED, res2.getStatus());

        // Create reservation 1003 and cancel it from Customer
        Reservation res3 = new Reservation(customer.getUserId(), cityPharmacy.getPharmacyId());
        res3.setReservationId(1003);
        res3.addItem(new ReservationItem(2, 2, 85.00));

        printCheck("Customer adds reservation 1003", true, customer.addReservation(res3));
        printCheck("City Care receives reservation 1003", true, cityPharmacy.receiveReservation(res3));

        printCheck("Customer cancels pending reservation 1003", true, customer.cancelReservation(1003));
        printCheck("Status after cancellation", ReservationStatus.CANCELLED, res3.getStatus());

        // Display all customer reservations
        customer.viewReservations();

        int totalTests = passedTests + failedTests;
        System.out.println("\n==================================================");
        System.out.println("        TEST SUMMARY");
        System.out.println("==================================================");
        System.out.println("Total tests:  " + totalTests);
        System.out.println("Passed tests: " + passedTests);
        System.out.println("Failed tests: " + failedTests);

        if (failedTests > 0) {
            System.out.println("STATUS: INTEGRATION TESTS FAILED");
            System.out.println("==================================================");
            System.exit(1);
        }

        System.out.println("STATUS: ALL INTEGRATION TESTS PASSED");
        System.out.println("==================================================");
    }

    private static void printSection(String title) {
        System.out.println("\n--------------------------------------------------");
        System.out.println(title);
        System.out.println("--------------------------------------------------");
    }

    private static void printCheck(String label, Object expected, Object actual) {
        boolean passed = (expected == null) ? (actual == null) : expected.equals(actual);
        if (passed) {
            passedTests++;
        } else {
            failedTests++;
        }
        String status = passed ? "[PASS]" : "[FAIL]";
        System.out.println(status + " " + label + " -> Expected: " + expected + " | Actual: " + actual);
    }
}
