package com.medfinder.dto;

import com.medfinder.model.Reservation;
import com.medfinder.model.ReservationItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ReservationResponse {

    private final int reservationId;
    private final int customerId;
    private final int pharmacyId;
    private final String status;
    private final String createdAt;
    private final String updatedAt;
    private final List<ReservationItemResponse> items;

    public ReservationResponse(int reservationId, int customerId, int pharmacyId,
                               String status, String createdAt, String updatedAt,
                               List<ReservationItemResponse> items) {
        this.reservationId = reservationId;
        this.customerId = customerId;
        this.pharmacyId = pharmacyId;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.items = (items == null)
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(items));
    }

    public static ReservationResponse fromReservation(Reservation reservation) {
        if (reservation == null) {
            throw new IllegalArgumentException("Reservation cannot be null.");
        }
        List<ReservationItemResponse> itemResponses = new ArrayList<>();
        for (ReservationItem item : reservation.getItems()) {
            itemResponses.add(ReservationItemResponse.fromReservationItem(item));
        }
        return new ReservationResponse(
                reservation.getReservationId(),
                reservation.getCustomerId(),
                reservation.getPharmacyId(),
                reservation.getStatus() == null ? null : reservation.getStatus().name(),
                reservation.getCreatedAt() == null ? null : reservation.getCreatedAt().toString(),
                reservation.getUpdatedAt() == null ? null : reservation.getUpdatedAt().toString(),
                itemResponses
        );
    }

    public int getReservationId() {
        return reservationId;
    }

    public int getCustomerId() {
        return customerId;
    }

    public int getPharmacyId() {
        return pharmacyId;
    }

    public String getStatus() {
        return status;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public List<ReservationItemResponse> getItems() {
        return items;
    }
}
