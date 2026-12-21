package com.medfinder.dto;

import com.medfinder.model.ReservationItem;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ReservationItemResponse {

    private final int itemId;
    private final int medicineId;
    private final int quantity;
    private final BigDecimal unitPrice;
    private final BigDecimal totalPrice;

    public ReservationItemResponse(int itemId, int medicineId, int quantity, BigDecimal unitPrice) {
        if (medicineId <= 0) {
            throw new IllegalArgumentException("Medicine ID must be positive.");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive.");
        }
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Unit price cannot be null or negative.");
        }
        this.itemId = itemId;
        this.medicineId = medicineId;
        this.quantity = quantity;
        this.unitPrice = unitPrice.setScale(2, RoundingMode.HALF_UP);
        this.totalPrice = this.unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public static ReservationItemResponse fromReservationItem(ReservationItem item) {
        if (item == null) {
            throw new IllegalArgumentException("ReservationItem cannot be null.");
        }
        return new ReservationItemResponse(
                item.getItemId(),
                item.getMedicineId(),
                item.getQuantity(),
                BigDecimal.valueOf(item.getPrice())
        );
    }

    public int getItemId() {
        return itemId;
    }

    public int getMedicineId() {
        return medicineId;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }
}
