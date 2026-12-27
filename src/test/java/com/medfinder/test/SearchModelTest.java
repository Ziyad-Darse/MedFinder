package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.model.Medicine;
import com.medfinder.model.Pharmacy;
import com.medfinder.service.Search;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class SearchModelTest {

    @Test
    void flatListNameAndCategorySearchesAreCaseInsensitiveAndDefensive() {
        Search search = new Search();
        ArrayList<Medicine> meds = new ArrayList<>();
        meds.add(new Medicine(1, "Paracetamol 500 mg", "", "Painkiller", "", 50.0, 10));
        meds.add(new Medicine(2, "Amoxicillin 250 mg", "", "Antibiotic", "", 120.0, 0));
        meds.add(new Medicine(3, "Acetylsalicylic Acid", "", "painkiller", "", 40.0, 5));

        ArrayList<Medicine> nameMatches = search.searchMedicineByName("para", meds);
        assertEquals(1, nameMatches.size());
        assertEquals("Paracetamol 500 mg", nameMatches.get(0).getMedicineName());
        nameMatches.clear();
        assertEquals(1, search.getSearchResults().size());

        ArrayList<Medicine> catMatches = search.searchByCategory("PAINKILLER", meds);
        assertEquals(2, catMatches.size());

        assertTrue(search.searchMedicineByName("   ", meds).isEmpty());
        assertTrue(search.searchByCategory(null, meds).isEmpty());
    }

    @Test
    void pharmacyWideSearchAndPriceComparisonFilterStockAndSortAscending() {
        Pharmacy expensive = new Pharmacy(1, "Alpha Pharmacy", "Bole", "+251111111111", "a@example.com", "08-20");
        expensive.addMedicine(new Medicine(1, "Paracetamol 500 mg", "", "Painkiller", "", 95.0, 12));

        Pharmacy cheapest = new Pharmacy(2, "Beta Pharmacy", "Piassa", "+251112222222", "b@example.com", "08-20");
        cheapest.addMedicine(new Medicine(1, "Paracetamol 500 mg", "", "Painkiller", "", 45.0, 4));

        Pharmacy outOfStock = new Pharmacy(3, "Gamma Pharmacy", "CMC", "+251113333333", "g@example.com", "08-20");
        outOfStock.addMedicine(new Medicine(1, "Paracetamol 500 mg", "", "Painkiller", "", 20.0, 0));

        ArrayList<Pharmacy> pharmacies = new ArrayList<>();
        pharmacies.add(expensive);
        pharmacies.add(cheapest);
        pharmacies.add(outOfStock);

        Search search = new Search();
        assertEquals(3, search.searchAcrossPharmaciesByName("paracetamol", pharmacies).size());
        assertEquals(2, search.searchAcrossPharmaciesByName("paracetamol", pharmacies, true).size());
        assertEquals(3, search.searchAcrossPharmaciesByCategory("painkiller", pharmacies).size());
        assertEquals(2, search.searchAcrossPharmaciesByCategory("painkiller", pharmacies, true).size());

        ArrayList<Medicine> compared = search.comparePricesAcrossPharmacies("paracetamol 500 mg", pharmacies);
        assertEquals(2, compared.size());
        assertEquals(45.0, compared.get(0).getPrice());
        assertEquals(95.0, compared.get(1).getPrice());
        assertEquals("Beta Pharmacy", search.getMatchedPharmacies().get(0).getPharmacyName());
        assertEquals("Alpha Pharmacy", search.getMatchedPharmacies().get(1).getPharmacyName());
    }
}
