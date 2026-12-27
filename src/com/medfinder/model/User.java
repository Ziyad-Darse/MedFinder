package com.medfinder.model;

public class User {

    // Attributes
    private int userId;
    private String username;
    private String email;
    private String password;
    private String role;

    // Constructor
    public User(int userId, String username, String email,
                String password, String role) {
        this.userId = userId;
        // Use setters so validation rules are applied on creation
        setUsername(username);
        setEmail(email);
        setPassword(password);
        setRole(role);
    }

    // Password-free constructor for database-hydrated User objects
    public User(int userId, String username, String email, String role) {
        this.userId = userId;
        setUsername(username);
        setEmail(email);
        this.password = null;
        setRole(role);
    }

    // Getters (userId is read-only)
    public int getUserId() {
        return userId;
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

    public String getRole() {
        return role;
    }

    // Setters with input validation
    public void setUsername(String username) {
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Username cannot be null or blank.");
        }
        this.username = username.trim();
    }

    public void setEmail(String email) {
        if (email == null || email.trim().isEmpty() || !email.contains("@")) {
            throw new IllegalArgumentException("Email must be a valid non-empty address containing '@'.");
        }
        this.email = email.trim();
    }

    public void setPassword(String password) {
        if (password == null || password.trim().isEmpty()) {
            throw new IllegalArgumentException("Password cannot be null or blank.");
        }
        this.password = password;
    }

    public void setRole(String role) {
        if (role == null || role.trim().isEmpty()) {
            throw new IllegalArgumentException("Role cannot be null or blank.");
        }
        this.role = role.trim();
    }

    // Null-safe login method
    public boolean login(String username, String password) {
        if (username != null && password != null
                && this.username != null && this.password != null
                && this.username.equals(username)
                && this.password.equals(password)) {
            System.out.println("Login successful!");
            return true;
        }

        System.out.println("Invalid username or password.");
        return false;
    }

    // Logout method
    public void logout() {
        System.out.println("User logged out successfully.");
    }

    // Update profile using validated setters
    public void updateProfile(String username, String email) {
        setUsername(username);
        setEmail(email);
        System.out.println("Profile updated successfully.");
    }

    // Display user information (never displays password)
    public void displayUserInfo() {
        System.out.println("User ID: " + userId);
        System.out.println("Username: " + username);
        System.out.println("Email: " + email);
        System.out.println("Role: " + role);
    }
}