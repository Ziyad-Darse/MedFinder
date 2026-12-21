package com.medfinder.dto;

public final class AuthResponse {

    private final String token;
    private final long expiresInSeconds;
    private final UserDto user;

    public AuthResponse(String token, long expiresInSeconds, UserDto user) {
        if (token == null || token.trim().isEmpty()) {
            throw new IllegalArgumentException("Token cannot be null or blank.");
        }
        if (expiresInSeconds <= 0) {
            throw new IllegalArgumentException("Expiration seconds must be positive.");
        }
        if (user == null) {
            throw new IllegalArgumentException("UserDto cannot be null.");
        }
        this.token = token;
        this.expiresInSeconds = expiresInSeconds;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public long getExpiresInSeconds() {
        return expiresInSeconds;
    }

    public UserDto getUser() {
        return user;
    }
}
