package com.medfinder.dto;

import java.math.BigDecimal;

public class UpdatePriceRequest {

    private BigDecimal price;

    public UpdatePriceRequest() {
    }

    public UpdatePriceRequest(BigDecimal price) {
        this.price = price;
    }

    public BigDecimal getPrice() {
        return price;
    }
}
