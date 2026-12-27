package com.medfinder.service;

import com.medfinder.model.Medicine;
import com.medfinder.repository.InventoryRepository;
import com.medfinder.repository.MedicineRepository;
import com.medfinder.repository.PharmacyRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.ArrayList;

public class InventoryService {

    public static final int MAX_MEDICINE_NAME_LENGTH = 150;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;
    public static final int MAX_CATEGORY_LENGTH = 100;
    public static final int MAX_MANUFACTURER_LENGTH = 150;
    public static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    private final MedicineRepository medicineRepository;
    private final InventoryRepository inventoryRepository;
    private final PharmacyRepository pharmacyRepository;

    public InventoryService() {
        this(new MedicineRepository(), new InventoryRepository(), new PharmacyRepository());
    }

    public InventoryService(MedicineRepository medicineRepository,
                            InventoryRepository inventoryRepository,
                            PharmacyRepository pharmacyRepository) {
        if (medicineRepository == null) {
            throw new IllegalArgumentException("MedicineRepository cannot be null.");
        }
        if (inventoryRepository == null) {
            throw new IllegalArgumentException("InventoryRepository cannot be null.");
        }
        if (pharmacyRepository == null) {
            throw new IllegalArgumentException("PharmacyRepository cannot be null.");
        }
        this.medicineRepository = medicineRepository;
        this.inventoryRepository = inventoryRepository;
        this.pharmacyRepository = pharmacyRepository;
    }

    public ArrayList<Medicine> searchCatalogByName(String name) throws SQLException {
        if (name == null || name.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return medicineRepository.searchByName(name.trim());
    }

    public Medicine createCatalogMedicine(String medicineName, String description,
                                          String category, String manufacturer) throws SQLException {
        String validName = validateRequiredText(medicineName, "Medicine name", MAX_MEDICINE_NAME_LENGTH);
        String validDesc = validateOptionalText(description, "Description", MAX_DESCRIPTION_LENGTH);
        String validCat = validateOptionalText(category, "Category", MAX_CATEGORY_LENGTH);
        String validMfg = validateOptionalText(manufacturer, "Manufacturer", MAX_MANUFACTURER_LENGTH);
        return medicineRepository.createMedicine(validName, validDesc, validCat, validMfg);
    }

    public ArrayList<Medicine> listPharmacyInventory(int pharmacyId) throws SQLException {
        validatePositiveId(pharmacyId, "Pharmacy ID");
        return inventoryRepository.listInventoryForPharmacy(pharmacyId);
    }

    public Medicine addInventoryItem(int pharmacyId, int medicineId,
                                     BigDecimal price, Integer quantityAvailable) throws SQLException {
        validatePositiveId(pharmacyId, "Pharmacy ID");
        validatePositiveId(medicineId, "Medicine ID");
        BigDecimal validPrice = validatePrice(price);
        int validQty = validateQuantity(quantityAvailable);

        if (pharmacyRepository.findById(pharmacyId) == null) {
            throw new IllegalArgumentException("Pharmacy not found with ID: " + pharmacyId);
        }
        if (medicineRepository.findById(medicineId) == null) {
            throw new IllegalArgumentException("Medicine not found with ID: " + medicineId);
        }

        inventoryRepository.addInventory(pharmacyId, medicineId, validPrice.doubleValue(), validQty);
        return inventoryRepository.findInventoryItem(pharmacyId, medicineId);
    }

    public Medicine updateInventoryPrice(int pharmacyId, int medicineId,
                                         BigDecimal newPrice) throws SQLException {
        validatePositiveId(pharmacyId, "Pharmacy ID");
        validatePositiveId(medicineId, "Medicine ID");
        BigDecimal validPrice = validatePrice(newPrice);

        boolean updated = inventoryRepository.updatePrice(pharmacyId, medicineId, validPrice.doubleValue());
        if (!updated) {
            return null;
        }
        return inventoryRepository.findInventoryItem(pharmacyId, medicineId);
    }

    public Medicine updateInventoryStock(int pharmacyId, int medicineId,
                                         Integer newQuantity) throws SQLException {
        validatePositiveId(pharmacyId, "Pharmacy ID");
        validatePositiveId(medicineId, "Medicine ID");
        int validQty = validateQuantity(newQuantity);

        boolean updated = inventoryRepository.updateQuantity(pharmacyId, medicineId, validQty);
        if (!updated) {
            return null;
        }
        return inventoryRepository.findInventoryItem(pharmacyId, medicineId);
    }

    public boolean removeInventoryItem(int pharmacyId, int medicineId) throws SQLException {
        validatePositiveId(pharmacyId, "Pharmacy ID");
        validatePositiveId(medicineId, "Medicine ID");
        return inventoryRepository.removeInventory(pharmacyId, medicineId);
    }

    private void validatePositiveId(int id, String fieldName) {
        if (id <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive.");
        }
    }

    private BigDecimal validatePrice(BigDecimal price) {
        if (price == null) {
            throw new IllegalArgumentException("Price is required.");
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Price cannot be negative.");
        }
        if (price.compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("Price exceeds the maximum allowed amount.");
        }
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    private int validateQuantity(Integer quantity) {
        if (quantity == null) {
            throw new IllegalArgumentException("Quantity available is required.");
        }
        if (quantity < 0) {
            throw new IllegalArgumentException("Quantity available cannot be negative.");
        }
        return quantity;
    }

    private String validateRequiredText(String value, String fieldName, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    private String validateOptionalText(String value, String fieldName, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }
}
