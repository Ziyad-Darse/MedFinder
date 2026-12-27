package com.medfinder.dto;

import com.medfinder.model.Medicine;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class InventoryItemDto {

    private final int pharmacyId;
    private final int medicineId;
    private final String medicineName;
    private final String description;
    private final String category;
    private final String manufacturer;
    private final BigDecimal price;
    private final int quantityAvailable;
    private final boolean available;

    public InventoryItemDto(int pharmacyId, int medicineId, String medicineName, String description,
                            String category, String manufacturer, BigDecimal price,
                            int quantityAvailable, boolean available) {
        this.pharmacyId = pharmacyId;
        this.medicineId = medicineId;
        this.medicineName = medicineName;
        this.description = description;
        this.category = category;
        this.manufacturer = manufacturer;
        this.price = price;
        this.quantityAvailable = quantityAvailable;
        this.available = available;
    }

    public static InventoryItemDto fromHydratedMedicine(int pharmacyId, Medicine medicine) {
        if (medicine == null) {
            throw new IllegalArgumentException("Medicine cannot be null.");
        }
        return new InventoryItemDto(
                pharmacyId,
                medicine.getMedicineId(),
                medicine.getMedicineName(),
                medicine.getDescription(),
                medicine.getCategory(),
                medicine.getManufacturer(),
                BigDecimal.valueOf(medicine.getPrice()).setScale(2, RoundingMode.HALF_UP),
                medicine.getQuantityAvailable(),
                medicine.isAvailable()
        );
    }

    public int getPharmacyId() {
        return pharmacyId;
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

    public BigDecimal getPrice() {
        return price;
    }

    public int getQuantityAvailable() {
        return quantityAvailable;
    }

    public boolean isAvailable() {
        return available;
    }
}
