package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.model.Medicine;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import com.medfinder.model.ReservationStatus;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class ModelValidationTest {

    @Test
    void medicineValidatesPriceQuantityAndStockMutations() {
        Medicine med = new Medicine(1, "  Paracetamol 500mg ", null, "Painkiller", "  EFDA ", 45.0, 10);
        assertEquals("Paracetamol 500mg", med.getMedicineName());
        assertEquals("", med.getDescription());
        assertEquals("EFDA", med.getManufacturer());
        assertTrue(med.isAvailable());

        assertThrows(IllegalArgumentException.class, () -> med.setMedicineName("  "));
        assertThrows(IllegalArgumentException.class, () -> med.setPrice(-0.01));
        assertThrows(IllegalArgumentException.class, () -> med.setQuantityAvailable(-1));

        assertFalse(med.addStock(0));
        assertFalse(med.addStock(-5));
        assertTrue(med.addStock(5));
        assertEquals(15, med.getQuantityAvailable());

        assertFalse(med.reduceStock(0));
        assertFalse(med.reduceStock(16));
        assertEquals(15, med.getQuantityAvailable());
        assertTrue(med.reduceStock(15));
        assertFalse(med.isAvailable());
    }

    @Test
    void pharmacyReturnsDefensiveCopiesAndRejectsDuplicatesAndInvalidFields() {
        Pharmacy pharmacy = new Pharmacy(
                10, "Kenema Pharmacy", "Addis Ababa", "+251115500001", "info@example.com", "08:00-20:00");
        assertThrows(IllegalArgumentException.class, () -> pharmacy.setEmail("missing-at-symbol"));
        assertThrows(IllegalArgumentException.class, () -> pharmacy.setPharmacyName("   "));

        Medicine med = new Medicine(1, "Amoxicillin 500mg", "", "Antibiotic", "", 120.0, 20);
        assertTrue(pharmacy.addMedicine(med));
        assertFalse(pharmacy.addMedicine(med));
        assertFalse(pharmacy.addMedicine(null));

        ArrayList<Medicine> medsCopy = pharmacy.getMedicines();
        medsCopy.clear();
        assertEquals(1, pharmacy.getMedicines().size(), "External list mutation must not affect Pharmacy.");

        ArrayList<Reservation> resCopy = pharmacy.getReservations();
        resCopy.add(new Reservation(2, 10));
        assertEquals(0, pharmacy.getReservations().size());
    }

    @Test
    void pharmacyApproveReservationAggregatesDuplicateItemsAndPreventsOverflow() {
        Pharmacy pharmacy = new Pharmacy(
                10, "Kenema Pharmacy", "Addis Ababa", "+251115500001", "info@example.com", "08:00-20:00");
        pharmacy.addMedicine(new Medicine(1, "Ibuprofen", "", "Painkiller", "", 50.0, 5));

        Reservation tooMuch = new Reservation(7, 10);
        tooMuch.setReservationId(101);
        tooMuch.addItem(new ReservationItem(1, 3, 50.0));
        tooMuch.addItem(new ReservationItem(1, 3, 50.0)); // combined 6 > stock 5
        assertTrue(pharmacy.receiveReservation(tooMuch));
        assertFalse(pharmacy.approveReservation(101));
        assertEquals(5, pharmacy.findMedicineById(1).getQuantityAvailable());
        assertEquals(ReservationStatus.PENDING, tooMuch.getStatus());

        Reservation overflow = new Reservation(8, 10);
        overflow.setReservationId(102);
        overflow.addItem(new ReservationItem(1, Integer.MAX_VALUE, 50.0));
        overflow.addItem(new ReservationItem(1, 1, 50.0));
        assertTrue(pharmacy.receiveReservation(overflow));
        assertFalse(pharmacy.approveReservation(102));
        assertEquals(5, pharmacy.findMedicineById(1).getQuantityAvailable());

        Reservation valid = new Reservation(9, 10);
        valid.setReservationId(103);
        valid.addItem(new ReservationItem(1, 2, 50.0));
        valid.addItem(new ReservationItem(1, 3, 50.0)); // combined 5 == stock 5
        assertTrue(pharmacy.receiveReservation(valid));
        assertTrue(pharmacy.approveReservation(103));
        assertEquals(0, pharmacy.findMedicineById(1).getQuantityAvailable());
        assertEquals(ReservationStatus.APPROVED, valid.getStatus());
        assertFalse(pharmacy.rejectReservation(103), "Approved reservation cannot be rejected.");
    }
}
