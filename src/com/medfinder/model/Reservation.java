package com.medfinder.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Reservation {

    private int reservationId;
    private int customerId;      // refers to users.id (Customer)
    private int pharmacyId;      // refers to pharmacies.id
    private ReservationStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<ReservationItem> items;

    // Empty constructor (useful when reading rows from the database)
    public Reservation() {
        this.items = new ArrayList<>();
        this.status = ReservationStatus.PENDING;
    }

    // Constructor for creating a new reservation
    public Reservation(int customerId, int pharmacyId) {
        this();
        this.customerId = customerId;
        this.pharmacyId = pharmacyId;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
    }

    // Helper methods
    public void addItem(ReservationItem item) {
        items.add(item);
    }

    public boolean isPending() {
        return status == ReservationStatus.PENDING;
    }

    // Getters and setters
    public int getReservationId() { return reservationId; }
    public void setReservationId(int reservationId) { this.reservationId = reservationId; }

    public int getCustomerId() { return customerId; }
    public void setCustomerId(int customerId) { this.customerId = customerId; }

    public int getPharmacyId() { return pharmacyId; }
    public void setPharmacyId(int pharmacyId) { this.pharmacyId = pharmacyId; }

    public ReservationStatus getStatus() { return status; }
    public void setStatus(ReservationStatus status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public List<ReservationItem> getItems() { return items; }
    public void setItems(List<ReservationItem> items) { this.items = items; }

    @Override
    public String toString() {
        return "Reservation{id=" + reservationId + ", customerId=" + customerId
                + ", pharmacyId=" + pharmacyId + ", status=" + status
                + ", items=" + items.size() + "}";
    }
}