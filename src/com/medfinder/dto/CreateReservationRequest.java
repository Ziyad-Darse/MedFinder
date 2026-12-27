package com.medfinder.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CreateReservationRequest {

    private int pharmacyId;
    private List<ReservationItemRequest> items;

    public CreateReservationRequest() {
    }

    public CreateReservationRequest(int pharmacyId, List<ReservationItemRequest> items) {
        this.pharmacyId = pharmacyId;
        this.items = (items == null) ? null : new ArrayList<>(items);
    }

    public int getPharmacyId() {
        return pharmacyId;
    }

    public List<ReservationItemRequest> getItems() {
        return (items == null) ? Collections.emptyList() : Collections.unmodifiableList(items);
    }
}
