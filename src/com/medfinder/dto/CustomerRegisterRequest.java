package com.medfinder.dto;

public class CustomerRegisterRequest {

    private String username;
    private String email;
    private String password;
    private String phoneNumber;
    private String address;

    public CustomerRegisterRequest() {
    }

    public CustomerRegisterRequest(String username, String email, String password,
                                   String phoneNumber, String address) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.phoneNumber = phoneNumber;
        this.address = address;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getAddress() {
        return address;
    }
}
