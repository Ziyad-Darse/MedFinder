package com.medfinder.model;

import java.time.LocalDateTime;
import java.util.ArrayList;

public class Customer extends User {

    // Customer-specific attributes
    private String phoneNumber;
    private String address;
    private ArrayList<Reservation> reservations;

    // Constructor
    public Customer(int userId, String username, String email,
                    String password, String phoneNumber, String address) {
        super(userId, username, email, password, "CUSTOMER");
        setPhoneNumber(phoneNumber);
        setAddress(address);
        this.reservations = new ArrayList<>();
    }

    // Password-free constructor for database-hydrated Customer objects
    public Customer(int userId, String username, String email,
                    String phoneNumber, String address) {
        super(userId, username, email, "CUSTOMER");
        setPhoneNumber(phoneNumber);
        setAddress(address);
        this.reservations = new ArrayList<>();
    }

    // Getters
    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getAddress() {
        return address;
    }

    // Return a defensive copy to protect internal list encapsulation
    public ArrayList<Reservation> getReservations() {
        return new ArrayList<>(reservations);
    }

    // Setters with input validation
    public void setPhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Phone number cannot be null or blank.");
        }
        this.phoneNumber = phoneNumber.trim();
    }

    public void setAddress(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Address cannot be null or blank.");
        }
        this.address = address.trim();
    }

    // Add a reservation for this customer
    public boolean addReservation(Reservation reservation) {
        if (reservation == null) {
            System.out.println("Cannot add a null reservation.");
            return false;
        }
        if (reservation.getCustomerId() == 0) {
            reservation.setCustomerId(getUserId());
        } else if (reservation.getCustomerId() != getUserId()) {
            System.out.println("Reservation belongs to a different customer.");
            return false;
        }
        reservations.add(reservation);
        return true;
    }

    // Cancel a pending reservation by its ID
    public boolean cancelReservation(int reservationId) {
        for (Reservation reservation : reservations) {
            if (reservation.getReservationId() == reservationId) {
                if (!reservation.isPending()) {
                    System.out.println("Only pending reservations can be cancelled.");
                    return false;
                }
                reservation.setStatus(ReservationStatus.CANCELLED);
                reservation.setUpdatedAt(LocalDateTime.now());
                System.out.println("Reservation " + reservationId + " cancelled.");
                return true;
            }
        }
        System.out.println("Reservation not found with ID: " + reservationId);
        return false;
    }

    // Display all reservations made by this customer
    public void viewReservations() {
        if (reservations.isEmpty()) {
            System.out.println("No reservations found.");
            return;
        }
        System.out.println("\n===== CUSTOMER RESERVATIONS =====");
        for (Reservation reservation : reservations) {
            System.out.println(reservation);
        }
    }

    // Override displayUserInfo to include customer-specific details
    @Override
    public void displayUserInfo() {
        super.displayUserInfo();
        System.out.println("Phone Number: " + phoneNumber);
        System.out.println("Address: " + address);
        System.out.println("Total Reservations: " + reservations.size());
    }
}
