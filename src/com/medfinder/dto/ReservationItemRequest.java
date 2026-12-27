package com.medfinder.dto;

public class ReservationItemRequest {

    private int medicineId;
    private int quantity;

    public ReservationItemRequest() {
    }

    public ReservationItemRequest(int medicineId, int quantity) {
        this.medicineId = medicineId;
        this.quantity = quantity;
    }

    public int getMedicineId() {
        return medicineId;
    }

    public int getQuantity() {
        return quantity;
    }
}
