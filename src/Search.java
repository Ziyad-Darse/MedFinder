
import java.util.ArrayList;

public class Search {

    // Attributes
    private String searchKeyword;
    private ArrayList<Medicine> searchResults;

    // Constructor
    public Search() {
        this.searchKeyword = "";
        this.searchResults = new ArrayList<>();
    }

    // Getters
    public String getSearchKeyword() {
        return searchKeyword;
    }

    public ArrayList<Medicine> getSearchResults() {
        return new ArrayList<>(searchResults);
    }

    // Search medicine by name
    public ArrayList<Medicine> searchMedicineByName(
            String name, ArrayList<Medicine> medicines) {

        searchKeyword = name;
        searchResults.clear();

        if (name == null || name.trim().isEmpty() || medicines == null) {
            return getSearchResults();
        }

        for (Medicine medicine : medicines) {
            if (medicine != null &&
                medicine.getMedicineName() != null &&
                medicine.getMedicineName().toLowerCase()
                    .contains(name.trim().toLowerCase())) {

                searchResults.add(medicine);
            }
        }

        return getSearchResults();
    }

    // Search medicine by category
    public ArrayList<Medicine> searchByCategory(
            String category, ArrayList<Medicine> medicines) {

        searchKeyword = category;
        searchResults.clear();

        if (category == null || category.trim().isEmpty()
                || medicines == null) {
            return getSearchResults();
        }

        for (Medicine medicine : medicines) {
            if (medicine != null &&
                medicine.getCategory() != null &&
                medicine.getCategory().equalsIgnoreCase(category.trim())) {

                searchResults.add(medicine);
            }
        }

        return getSearchResults();
    }

    // Display search results
    public void displaySearchResults() {

        if (searchResults.isEmpty()) {
            System.out.println("No medicines found.");
            return;
        }

        System.out.println("\n===== MEDICINE SEARCH RESULTS =====");

        for (Medicine medicine : searchResults) {
            medicine.displayMedicineInfo();
            System.out.println("----------------------------------");
        }

        System.out.println("Total results: " + searchResults.size());
    }

    // Clear previous search results
    public void clearSearchResults() {
        searchResults.clear();
        searchKeyword = "";
    }
}
