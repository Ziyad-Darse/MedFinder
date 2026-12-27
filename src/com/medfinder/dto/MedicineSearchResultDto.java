package com.medfinder.dto;

import com.medfinder.model.MedicineSearchResult;
import java.math.BigDecimal;

public final class MedicineSearchResultDto {

    private final int medicineId;
    private final String medicineName;
    private final String description;
    private final String category;
    private final String manufacturer;
    private final int pharmacyId;
    private final String pharmacyName;
    private final String pharmacyAddress;
    private final String pharmacyPhone;
    private final BigDecimal price;
    private final int availableQuantity;
    private final boolean available;
    private final Double latitude;
    private final Double longitude;
    private final Double distanceKm;
    private final boolean isPrototype;
    private final boolean isEstimated;

    public MedicineSearchResultDto(int medicineId, String medicineName, String description,
                                   String category, String manufacturer, int pharmacyId,
                                   String pharmacyName, String pharmacyAddress,
                                   String pharmacyPhone, BigDecimal price,
                                   int availableQuantity, boolean available) {
        this(medicineId, medicineName, description, category, manufacturer,
                pharmacyId, pharmacyName, pharmacyAddress, pharmacyPhone,
                price, availableQuantity, available, null, null, null, false, false);
    }

    public MedicineSearchResultDto(int medicineId, String medicineName, String description,
                                   String category, String manufacturer, int pharmacyId,
                                   String pharmacyName, String pharmacyAddress,
                                   String pharmacyPhone, BigDecimal price,
                                   int availableQuantity, boolean available,
                                   Double latitude, Double longitude, Double distanceKm,
                                   boolean isPrototype, boolean isEstimated) {
        this.medicineId = medicineId;
        this.medicineName = medicineName;
        this.description = description;
        this.category = category;
        this.manufacturer = manufacturer;
        this.pharmacyId = pharmacyId;
        this.pharmacyName = pharmacyName;
        this.pharmacyAddress = pharmacyAddress;
        this.pharmacyPhone = pharmacyPhone;
        this.price = price;
        this.availableQuantity = availableQuantity;
        this.available = available;
        this.latitude = latitude;
        this.longitude = longitude;
        this.distanceKm = distanceKm;
        this.isPrototype = isPrototype;
        this.isEstimated = isEstimated;
    }

    public static MedicineSearchResultDto fromModel(MedicineSearchResult result) {
        if (result == null) {
            throw new IllegalArgumentException("MedicineSearchResult cannot be null.");
        }
        return new MedicineSearchResultDto(
                result.getMedicineId(),
                result.getMedicineName(),
                result.getDescription(),
                result.getCategory(),
                result.getManufacturer(),
                result.getPharmacyId(),
                result.getPharmacyName(),
                result.getPharmacyAddress(),
                result.getPharmacyPhone(),
                result.getPrice(),
                result.getAvailableQuantity(),
                result.isAvailable(),
                result.getLatitude(),
                result.getLongitude(),
                result.getDistanceKm(),
                result.isPrototype(),
                result.isEstimated()
        );
    }

    public int getMedicineId() {
        return medicineId;
    }

    public String getMedicineName() {
        return medicineName;
    }

    public String getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public int getPharmacyId() {
        return pharmacyId;
    }

    public String getPharmacyName() {
        return pharmacyName;
    }

    public String getPharmacyAddress() {
        return pharmacyAddress;
    }

    public String getPharmacyPhone() {
        return pharmacyPhone;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getAvailableQuantity() {
        return availableQuantity;
    }

    public boolean isAvailable() {
        return available;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public Double getDistanceKm() {
        return distanceKm;
    }

    public boolean isPrototype() {
        return isPrototype;
    }

    public boolean isEstimated() {
        return isEstimated;
    }
}
