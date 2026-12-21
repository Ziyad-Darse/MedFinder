package com.medfinder.model;

public class Medicine {

    // Attributes
    private int medicineId;
    private String medicineName;
    private String description;
    private String category;
    private String manufacturer;
    private double price;
    private int quantityAvailable;

    // Constructor
    public Medicine(int medicineId, String medicineName,
                    String description, String category,
                    String manufacturer, double price,
                    int quantityAvailable) {

        this.medicineId = medicineId;
        // Use setters so validation rules are applied when creating a Medicine
        setMedicineName(medicineName);
        setDescription(description);
        setCategory(category);
        setManufacturer(manufacturer);
        setPrice(price);
        setQuantityAvailable(quantityAvailable);
    }

    // Getters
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

    public double getPrice() {
        return price;
    }

    public int getQuantityAvailable() {
        return quantityAvailable;
    }

    // Setters with input validation
    public void setMedicineName(String medicineName) {
        if (medicineName == null || medicineName.trim().isEmpty()) {
            throw new IllegalArgumentException("Medicine name cannot be null or blank.");
        }
        this.medicineName = medicineName.trim();
    }

    public void setDescription(String description) {
        this.description = (description == null) ? "" : description.trim();
    }

    public void setCategory(String category) {
        this.category = (category == null) ? "" : category.trim();
    }

    public void setManufacturer(String manufacturer) {
        this.manufacturer = (manufacturer == null) ? "" : manufacturer.trim();
    }

    public void setPrice(double price) {
        if (price < 0) {
            throw new IllegalArgumentException("Price cannot be negative.");
        }
        this.price = price;
    }

    public void setQuantityAvailable(int quantityAvailable) {
        if (quantityAvailable < 0) {
            throw new IllegalArgumentException("Quantity available cannot be negative.");
        }
        this.quantityAvailable = quantityAvailable;
    }

    // Check if at least one unit is in stock
    public boolean isAvailable() {
        return quantityAvailable > 0;
    }

    // Increase stock when new units arrive
    public boolean addStock(int amount) {
        if (amount <= 0) {
            System.out.println("Invalid amount: stock to add must be greater than 0.");
            return false;
        }
        quantityAvailable += amount;
        return true;
    }

    // Decrease stock when units are reserved or sold
    public boolean reduceStock(int amount) {
        if (amount <= 0) {
            System.out.println("Invalid amount: stock to reduce must be greater than 0.");
            return false;
        }
        if (amount > quantityAvailable) {
            System.out.println("Insufficient stock: requested " + amount
                    + ", but only " + quantityAvailable + " available.");
            return false;
        }
        quantityAvailable -= amount;
        return true;
    }

    // Display medicine information
    public void displayMedicineInfo() {
        System.out.println("Medicine ID: " + medicineId);
        System.out.println("Name: " + medicineName);
        System.out.println("Description: " + description);
        System.out.println("Category: " + category);
        System.out.println("Manufacturer: " + manufacturer);
        System.out.println("Price: " + price);
        System.out.println("Available Quantity: " + quantityAvailable);
    }
}
