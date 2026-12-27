package com.medfinder.dto;

import com.medfinder.model.Medicine;

public final class MedicineDto {

    private final int medicineId;
    private final String medicineName;
    private final String description;
    private final String category;
    private final String manufacturer;

    public MedicineDto(int medicineId, String medicineName, String description,
                       String category, String manufacturer) {
        this.medicineId = medicineId;
        this.medicineName = medicineName;
        this.description = description;
        this.category = category;
        this.manufacturer = manufacturer;
    }

    public static MedicineDto fromModel(Medicine medicine) {
        if (medicine == null) {
            throw new IllegalArgumentException("Medicine cannot be null.");
        }
        return new MedicineDto(
                medicine.getMedicineId(),
                medicine.getMedicineName(),
                medicine.getDescription(),
                medicine.getCategory(),
                medicine.getManufacturer()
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
}
