package com.medfinder.model;

public class ReservationItem {

    private int itemId;
    private int reservationId;   // which reservation this item belongs to
    private int medicineId;      // which medicine was reserved
    private int quantity;        // how many units
    private double price;        // price per unit at the time of reservation

    // Empty constructor (useful when reading rows from the database)
    public ReservationItem() {
    }

    // Constructor for creating a new item
    public ReservationItem(int medicineId, int quantity, double price) {
        this.medicineId = medicineId;
        this.quantity = quantity;
        this.price = price;
    }

    // Helper method
    public double getTotalPrice() {
        return quantity * price;
    }

    // Getters and setters
    public int getItemId() { return itemId; }
    public void setItemId(int itemId) { this.itemId = itemId; }

    public int getReservationId() { return reservationId; }
    public void setReservationId(int reservationId) { this.reservationId = reservationId; }

    public int getMedicineId() { return medicineId; }
    public void setMedicineId(int medicineId) { this.medicineId = medicineId; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }

    @Override
    public String toString() {
        return "ReservationItem{medicineId=" + medicineId
                + ", quantity=" + quantity
                + ", price=" + price + "}";
    }
}