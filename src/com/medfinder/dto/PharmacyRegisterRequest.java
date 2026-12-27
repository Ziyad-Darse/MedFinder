package com.medfinder.dto;

public class PharmacyRegisterRequest {

    private String username;
    private String loginEmail;
    private String password;
    private String pharmacyName;
    private String address;
    private String phoneNumber;
    private String contactEmail;
    private String openingHours;

    public PharmacyRegisterRequest() {
    }

    public PharmacyRegisterRequest(String username, String loginEmail, String password,
                                   String pharmacyName, String address, String phoneNumber,
                                   String contactEmail, String openingHours) {
        this.username = username;
        this.loginEmail = loginEmail;
        this.password = password;
        this.pharmacyName = pharmacyName;
        this.address = address;
        this.phoneNumber = phoneNumber;
        this.contactEmail = contactEmail;
        this.openingHours = openingHours;
    }

    public String getUsername() {
        return username;
    }

    public String getLoginEmail() {
        return loginEmail;
    }

    public String getPassword() {
        return password;
    }

    public String getPharmacyName() {
        return pharmacyName;
    }

    public String getAddress() {
        return address;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getOpeningHours() {
        return openingHours;
    }
}
