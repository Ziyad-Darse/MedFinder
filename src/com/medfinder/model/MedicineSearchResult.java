package com.medfinder.model;

import java.math.BigDecimal;

public class MedicineSearchResult {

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
    private final Double latitude;
    private final Double longitude;
    private final Double distanceKm;
    private final boolean isPrototype;
    private final boolean isEstimated;

    public MedicineSearchResult(int medicineId, String medicineName, String description,
                                String category, String manufacturer, int pharmacyId,
                                String pharmacyName, String pharmacyAddress,
                                String pharmacyPhone, BigDecimal price,
                                int availableQuantity) {
        this(medicineId, medicineName, description, category, manufacturer,
                pharmacyId, pharmacyName, pharmacyAddress, pharmacyPhone,
                price, availableQuantity, null, null, null, false, false);
    }

    public MedicineSearchResult(int medicineId, String medicineName, String description,
                                String category, String manufacturer, int pharmacyId,
                                String pharmacyName, String pharmacyAddress,
                                String pharmacyPhone, BigDecimal price,
                                int availableQuantity, Double latitude, Double longitude,
                                Double distanceKm, boolean isPrototype, boolean isEstimated) {
        if (medicineId <= 0) {
            throw new IllegalArgumentException("Medicine ID must be positive.");
        }
        if (pharmacyId <= 0) {
            throw new IllegalArgumentException("Pharmacy ID must be positive.");
        }
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Price cannot be null or negative.");
        }
        if (availableQuantity < 0) {
            throw new IllegalArgumentException("Available quantity cannot be negative.");
        }
        if (latitude != null && (!Double.isFinite(latitude) || latitude < -90.0 || latitude > 90.0)) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90.");
        }
        if (longitude != null && (!Double.isFinite(longitude) || longitude < -180.0 || longitude > 180.0)) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180.");
        }
        if (distanceKm != null && (!Double.isFinite(distanceKm) || distanceKm < 0.0)) {
            throw new IllegalArgumentException("Distance cannot be negative or non-finite.");
        }

        this.medicineId = medicineId;
        this.medicineName = requireText(medicineName, "Medicine name");
        this.description = normalizeOptional(description);
        this.category = normalizeOptional(category);
        this.manufacturer = normalizeOptional(manufacturer);
        this.pharmacyId = pharmacyId;
        this.pharmacyName = requireText(pharmacyName, "Pharmacy name");
        this.pharmacyAddress = requireText(pharmacyAddress, "Pharmacy address");
        this.pharmacyPhone = requireText(pharmacyPhone, "Pharmacy phone");
        this.price = price;
        this.availableQuantity = availableQuantity;
        this.latitude = latitude;
        this.longitude = longitude;
        this.distanceKm = distanceKm;
        this.isPrototype = isPrototype;
        this.isEstimated = isEstimated;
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
        return availableQuantity > 0;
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

    private String requireText(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        }
        return value.trim();
    }

    private String normalizeOptional(String value) {
        return (value == null) ? "" : value.trim();
    }
}
