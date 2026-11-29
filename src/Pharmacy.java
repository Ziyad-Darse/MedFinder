public class Pharmacy {

    // Pharmacy attributes
    private int pharmacyId;
    private String name;
    private String address;
    private String phoneNumber;
    private String email;
    private double latitude;
    private double longitude;

    // Empty constructor
    public Pharmacy() {
    }

    // Constructor for creating a new pharmacy
    public Pharmacy(int pharmacyId, String name, String address,
                    String phoneNumber, String email,
                    double latitude, double longitude) {

        this.pharmacyId = pharmacyId;
        this.name = name;
        this.address = address;
        this.phoneNumber = phoneNumber;
        this.email = email;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    // Getters and setters
    public int getPharmacyId() { return pharmacyId; }
    public void setPharmacyId(int pharmacyId) {
        this.pharmacyId = pharmacyId;
    }

    public String getName() { return name; }
    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() { return address; }
    public void setAddress(String address) {
        this.address = address;
    }

    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getEmail() { return email; }
    public void setEmail(String email) {
        this.email = email;
    }

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    @Override
    public String toString() {
        return "Pharmacy{id=" + pharmacyId
                + ", name='" + name + '\''
                + ", address='" + address + '\''
                + ", phoneNumber='" + phoneNumber + '\''
                + ", email='" + email + '\''
                + ", latitude=" + latitude
                + ", longitude=" + longitude
                + "}";
    }
}

