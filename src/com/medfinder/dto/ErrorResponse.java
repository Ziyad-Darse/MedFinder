package com.medfinder.dto;

import java.time.Instant;

public final class ErrorResponse {

    private final int status;
    private final String error;
    private final String message;
    private final String timestamp;

    public ErrorResponse(int status, String error, String message) {
        this.status = status;
        this.error = (error == null || error.trim().isEmpty()) ? "Error" : error.trim();
        this.message = (message == null) ? "" : message.trim();
        this.timestamp = Instant.now().toString();
    }

    public int getStatus() {
        return status;
    }

    public String getError() {
        return error;
    }

    public String getMessage() {
        return message;
    }

    public String getTimestamp() {
        return timestamp;
    }
}
