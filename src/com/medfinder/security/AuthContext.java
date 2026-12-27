package com.medfinder.security;

public final class AuthContext {

    private final int userId;
    private final String role;

    public AuthContext(int userId, String role) {
        if (userId <= 0) {
            throw new IllegalArgumentException("User ID must be positive.");
        }
        if (role == null || role.trim().isEmpty()) {
            throw new IllegalArgumentException("Role cannot be null or blank.");
        }
        this.userId = userId;
        this.role = role.trim().toUpperCase();
    }

    public int getUserId() {
        return userId;
    }

    public String getRole() {
        return role;
    }
}
