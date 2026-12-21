package com.medfinder.dto;

public class UpdateStockRequest {

    private Integer quantityAvailable;

    public UpdateStockRequest() {
    }

    public UpdateStockRequest(Integer quantityAvailable) {
        this.quantityAvailable = quantityAvailable;
    }

    public Integer getQuantityAvailable() {
        return quantityAvailable;
    }
}
