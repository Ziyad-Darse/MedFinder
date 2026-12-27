package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.model.Customer;
import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationStatus;
import com.medfinder.model.User;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class UserCustomerTest {

    @Test
    void passwordFreeConstructorsKeepPasswordNullForDatabaseHydration() {
        User user = new User(1, "  alice ", " alice@example.com ", "PHARMACY");
        assertEquals(1, user.getUserId());
        assertEquals("alice", user.getUsername());
        assertEquals("alice@example.com", user.getEmail());
        assertNull(user.getPassword());
        assertEquals("PHARMACY", user.getRole());
        assertFalse(user.login("alice", "anything"));

        Customer customer = new Customer(2, "bob", "bob@example.com", "+251911000000", "Bole");
        assertNull(customer.getPassword());
        assertEquals("CUSTOMER", customer.getRole());
        assertEquals("Bole", customer.getAddress());
    }

    @Test
    void userValidatesMutatorsAndNullSafeLogin() {
        User user = new User(5, "demo", "demo@example.com", "Pass@123", "CUSTOMER");
        assertTrue(user.login("demo", "Pass@123"));
        assertFalse(user.login(null, "Pass@123"));
        assertFalse(user.login("demo", null));
        assertFalse(user.login("demo", "wrong"));

        assertThrows(IllegalArgumentException.class, () -> user.setEmail("invalid-email"));
        assertThrows(IllegalArgumentException.class, () -> user.setUsername(" "));
        assertThrows(IllegalArgumentException.class, () -> user.setPassword(" "));
        assertThrows(IllegalArgumentException.class, () -> user.setRole(" "));

        user.updateProfile("demo2", "demo2@example.com");
        assertEquals("demo2", user.getUsername());
        assertEquals("demo2@example.com", user.getEmail());
    }

    @Test
    void customerEnforcesOwnershipDefensiveCopiesAndPendingOnlyCancellation() {
        Customer customer = new Customer(10, "hana", "hana@example.com", "Secret1!", "+251911111111", "Kazanchis");
        assertTrue(customer instanceof User);

        Reservation wrongOwner = new Reservation(99, 2);
        wrongOwner.setReservationId(1);
        assertFalse(customer.addReservation(wrongOwner));
        assertFalse(customer.addReservation(null));

        Reservation pending = new Reservation(0, 2);
        pending.setReservationId(20);
        assertTrue(customer.addReservation(pending));
        assertEquals(10, pending.getCustomerId(), "Customer should stamp its userId when reservation customerId is 0.");

        ArrayList<Reservation> copy = customer.getReservations();
        copy.clear();
        assertEquals(1, customer.getReservations().size());

        assertTrue(customer.cancelReservation(20));
        assertEquals(ReservationStatus.CANCELLED, pending.getStatus());
        assertFalse(customer.cancelReservation(20), "Already-cancelled reservation cannot be cancelled again.");
        assertFalse(customer.cancelReservation(999));
    }
}
