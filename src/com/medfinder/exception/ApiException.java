package com.medfinder.exception;

public class ApiException extends RuntimeException {

    private final int statusCode;

    public ApiException(int statusCode, String message) {
        super(message);
        if (statusCode < 400 || statusCode > 599) {
            throw new IllegalArgumentException("HTTP error status code must be between 400 and 599.");
        }
        this.statusCode = statusCode;
    }

    public ApiException(int statusCode, String message, Throwable cause) {
        super(message, cause);
        if (statusCode < 400 || statusCode > 599) {
            throw new IllegalArgumentException("HTTP error status code must be between 400 and 599.");
        }
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
