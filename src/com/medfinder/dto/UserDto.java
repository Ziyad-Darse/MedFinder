package com.medfinder.dto;

import com.medfinder.model.User;

public final class UserDto {

    private final int userId;
    private final String username;
    private final String email;
    private final String role;

    public UserDto(int userId, String username, String email, String role) {
        if (userId <= 0) {
            throw new IllegalArgumentException("User ID must be positive.");
        }
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Username cannot be null or blank.");
        }
        if (email == null || email.trim().isEmpty()) {
            throw new IllegalArgumentException("Email cannot be null or blank.");
        }
        if (role == null || role.trim().isEmpty()) {
            throw new IllegalArgumentException("Role cannot be null or blank.");
        }
        this.userId = userId;
        this.username = username.trim();
        this.email = email.trim();
        this.role = role.trim().toUpperCase();
    }

    public static UserDto fromUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User cannot be null.");
        }
        return new UserDto(user.getUserId(), user.getUsername(), user.getEmail(), user.getRole());
    }

    public int getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }
}
