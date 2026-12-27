package com.medfinder.dto;

import java.math.BigDecimal;

public class AddInventoryRequest {

    private int medicineId;
    private BigDecimal price;
    private Integer quantityAvailable;

    public AddInventoryRequest() {
    }

    public AddInventoryRequest(int medicineId, BigDecimal price, Integer quantityAvailable) {
        this.medicineId = medicineId;
        this.price = price;
        this.quantityAvailable = quantityAvailable;
    }

    public int getMedicineId() {
        return medicineId;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public Integer getQuantityAvailable() {
        return quantityAvailable;
    }
}
