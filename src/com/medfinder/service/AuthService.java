package com.medfinder.service;

import com.medfinder.model.Customer;
import com.medfinder.model.Pharmacy;
import com.medfinder.model.User;
import com.medfinder.repository.CustomerRepository;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.repository.UserRepository;
import java.sql.SQLException;
import java.util.regex.Pattern;

public class AuthService {

    public static final int MAX_USERNAME_LENGTH = 50;
    public static final int MAX_EMAIL_LENGTH = 254;
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_LENGTH = 128;
    public static final int MAX_PHONE_LENGTH = 20;
    public static final int MAX_ADDRESS_LENGTH = 255;
    public static final int MAX_PHARMACY_NAME_LENGTH = 120;
    public static final int MAX_OPENING_HOURS_LENGTH = 100;

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final PharmacyRepository pharmacyRepository;

    public AuthService() {
        this(new UserRepository(), new CustomerRepository(), new PharmacyRepository());
    }

    public AuthService(UserRepository userRepository,
                       CustomerRepository customerRepository,
                       PharmacyRepository pharmacyRepository) {
        if (userRepository == null) {
            throw new IllegalArgumentException("UserRepository cannot be null.");
        }
        if (customerRepository == null) {
            throw new IllegalArgumentException("CustomerRepository cannot be null.");
        }
        if (pharmacyRepository == null) {
            throw new IllegalArgumentException("PharmacyRepository cannot be null.");
        }
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.pharmacyRepository = pharmacyRepository;
    }

    /**
     * Validates inputs and registers a new customer account atomically.
     */
    public Customer registerCustomer(String username, String email, String rawPassword,
                                     String phoneNumber, String address) throws SQLException {
        String validUsername = validateRequiredText(username, "Username", MAX_USERNAME_LENGTH);
        String validEmail = validateEmail(email, "Email");
        validatePasswordStrength(rawPassword);
        String validPhone = validateRequiredText(phoneNumber, "Phone number", MAX_PHONE_LENGTH);
        String validAddress = validateRequiredText(address, "Address", MAX_ADDRESS_LENGTH);

        return customerRepository.createCustomer(
                validUsername, validEmail, rawPassword, validPhone, validAddress);
    }

    /**
     * Validates inputs and registers a new pharmacy owner account and pharmacy profile atomically.
     */
    public Pharmacy registerPharmacy(String username, String loginEmail, String rawPassword,
                                     String pharmacyName, String address, String phoneNumber,
                                     String contactEmail, String openingHours) throws SQLException {
        String validUsername = validateRequiredText(username, "Username", MAX_USERNAME_LENGTH);
        String validLoginEmail = validateEmail(loginEmail, "Login email");
        validatePasswordStrength(rawPassword);
        String validPharmacyName = validateRequiredText(pharmacyName, "Pharmacy name", MAX_PHARMACY_NAME_LENGTH);
        String validAddress = validateRequiredText(address, "Address", MAX_ADDRESS_LENGTH);
        String validPhone = validateRequiredText(phoneNumber, "Phone number", MAX_PHONE_LENGTH);
        String validContactEmail = validateEmail(contactEmail, "Contact email");
        String validOpeningHours = validateRequiredText(openingHours, "Opening hours", MAX_OPENING_HOURS_LENGTH);

        return pharmacyRepository.createPharmacy(
                validUsername, validLoginEmail, rawPassword,
                validPharmacyName, validAddress, validPhone, validContactEmail, validOpeningHours);
    }

    /**
     * Authenticates a user by username or email.
     * Returns null for blank, oversized, or failed authentication inputs.
     */
    public User login(String usernameOrEmail, String rawPassword) throws SQLException {
        if (usernameOrEmail == null || usernameOrEmail.trim().isEmpty()
                || rawPassword == null || rawPassword.isEmpty()) {
            return null;
        }
        String trimmedIdentifier = usernameOrEmail.trim();
        if (trimmedIdentifier.length() > MAX_EMAIL_LENGTH || rawPassword.length() > MAX_PASSWORD_LENGTH) {
            return null;
        }
        return userRepository.authenticate(trimmedIdentifier, rawPassword);
    }

    /**
     * Authenticates a customer account and loads their Customer profile.
     * Returns null if authentication fails or the account does not have the CUSTOMER role.
     */
    public Customer loginCustomer(String usernameOrEmail, String rawPassword) throws SQLException {
        User authenticated = login(usernameOrEmail, rawPassword);
        if (authenticated == null || !"CUSTOMER".equalsIgnoreCase(authenticated.getRole())) {
            return null;
        }
        return customerRepository.findByUserId(authenticated.getUserId());
    }

    /**
     * Authenticates a pharmacy owner account and loads their Pharmacy profile.
     * Returns null if authentication fails or the account does not have the PHARMACY role.
     */
    public Pharmacy loginPharmacy(String usernameOrEmail, String rawPassword) throws SQLException {
        User authenticated = login(usernameOrEmail, rawPassword);
        if (authenticated == null || !"PHARMACY".equalsIgnoreCase(authenticated.getRole())) {
            return null;
        }
        return pharmacyRepository.findByOwnerUserId(authenticated.getUserId());
    }

    /**
     * Checks whether a username is currently available (case-insensitive).
     * Database uniqueness constraints still enforce uniqueness at insert time.
     */
    public boolean isUsernameAvailable(String username) throws SQLException {
        String validUsername = validateRequiredText(username, "Username", MAX_USERNAME_LENGTH);
        return userRepository.findByUsername(validUsername) == null;
    }

    /**
     * Checks whether an email address is currently available (case-insensitive).
     * Database uniqueness constraints still enforce uniqueness at insert time.
     */
    public boolean isEmailAvailable(String email) throws SQLException {
        String validEmail = validateEmail(email, "Email");
        return userRepository.findByEmail(validEmail) == null;
    }

    private String validateRequiredText(String value, String fieldName, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    private String validateEmail(String email, String fieldName) {
        String trimmed = validateRequiredText(email, fieldName, MAX_EMAIL_LENGTH);
        if (!EMAIL_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(fieldName + " must be a valid email address.");
        }
        return trimmed;
    }

    private void validatePasswordStrength(String rawPassword) {
        if (rawPassword == null || rawPassword.trim().isEmpty()) {
            throw new IllegalArgumentException("Password cannot be null or blank.");
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "Password must be at least " + MIN_PASSWORD_LENGTH + " characters long.");
        }
        if (rawPassword.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "Password must not exceed " + MAX_PASSWORD_LENGTH + " characters.");
        }
    }
}
