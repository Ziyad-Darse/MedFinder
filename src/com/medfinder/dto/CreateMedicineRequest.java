package com.medfinder.dto;

public class CreateMedicineRequest {

    private String medicineName;
    private String description;
    private String category;
    private String manufacturer;

    public CreateMedicineRequest() {
    }

    public CreateMedicineRequest(String medicineName, String description, String category, String manufacturer) {
        this.medicineName = medicineName;
        this.description = description;
        this.category = category;
        this.manufacturer = manufacturer;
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
