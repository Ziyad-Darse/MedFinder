package com.medfinder.controller;

import com.medfinder.api.HttpHelper;
import com.medfinder.dto.AuthResponse;
import com.medfinder.dto.CustomerRegisterRequest;
import com.medfinder.dto.LoginRequest;
import com.medfinder.dto.PharmacyRegisterRequest;
import com.medfinder.dto.UserDto;
import com.medfinder.exception.ApiException;
import com.medfinder.model.Customer;
import com.medfinder.model.User;
import com.medfinder.security.TokenService;
import com.medfinder.service.AuthService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.sql.SQLException;

public class AuthController implements HttpHandler {

    private static final String PATH_REGISTER_CUSTOMER = "/api/auth/register/customer";
    private static final String PATH_REGISTER_PHARMACY = "/api/auth/register/pharmacy";
    private static final String PATH_LOGIN = "/api/auth/login";

    private final AuthService authService;
    private final TokenService tokenService;

    public AuthController() {
        this(new AuthService(), new TokenService());
    }

    public AuthController(AuthService authService, TokenService tokenService) {
        if (authService == null) {
            throw new IllegalArgumentException("AuthService cannot be null.");
        }
        if (tokenService == null) {
            throw new IllegalArgumentException("TokenService cannot be null.");
        }
        this.authService = authService;
        this.tokenService = tokenService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if ("OPTIONS".equalsIgnoreCase(method)) {
                HttpHelper.sendEmpty(exchange, 204);
                return;
            }
            if (!"POST".equalsIgnoreCase(method)) {
                throw new ApiException(405, "Method not allowed. Use POST.");
            }

            String path = exchange.getRequestURI().getPath();
            if (PATH_REGISTER_CUSTOMER.equals(path)) {
                handleRegisterCustomer(exchange);
            } else if (PATH_REGISTER_PHARMACY.equals(path)) {
                handleRegisterPharmacy(exchange);
            } else if (PATH_LOGIN.equals(path)) {
                handleLogin(exchange);
            } else {
                throw new ApiException(404, "Endpoint not found.");
            }
        } catch (Exception e) {
            HttpHelper.handleException(exchange, e);
        }
    }

    private void handleRegisterCustomer(HttpExchange exchange) throws IOException, SQLException {
        CustomerRegisterRequest req = HttpHelper.readJsonBody(exchange, CustomerRegisterRequest.class);
        try {
            Customer customer = authService.registerCustomer(
                    req.getUsername(),
                    req.getEmail(),
                    req.getPassword(),
                    req.getPhoneNumber(),
                    req.getAddress()
            );
            AuthResponse response = buildAuthResponse(customer);
            HttpHelper.sendJson(exchange, 201, response);
        } catch (IllegalArgumentException e) {
            throw mapValidationOrDuplicateException(e);
        }
    }

    private void handleRegisterPharmacy(HttpExchange exchange) throws IOException, SQLException {
        PharmacyRegisterRequest req = HttpHelper.readJsonBody(exchange, PharmacyRegisterRequest.class);
        try {
            authService.registerPharmacy(
                    req.getUsername(),
                    req.getLoginEmail(),
                    req.getPassword(),
                    req.getPharmacyName(),
                    req.getAddress(),
                    req.getPhoneNumber(),
                    req.getContactEmail(),
                    req.getOpeningHours()
            );
            // Authenticate the newly registered pharmacy owner account to issue a token
            User owner = authService.login(req.getUsername(), req.getPassword());
            if (owner == null) {
                throw new ApiException(500, "Account created, but automatic login failed.");
            }
            AuthResponse response = buildAuthResponse(owner);
            HttpHelper.sendJson(exchange, 201, response);
        } catch (IllegalArgumentException e) {
            throw mapValidationOrDuplicateException(e);
        }
    }

    private void handleLogin(HttpExchange exchange) throws IOException, SQLException {
        LoginRequest req = HttpHelper.readJsonBody(exchange, LoginRequest.class);
        if (isBlank(req.getUsernameOrEmail()) || req.getPassword() == null || req.getPassword().isEmpty()) {
            throw new ApiException(400, "Username or email and password are required.");
        }
        if (req.getUsernameOrEmail().trim().length() > AuthService.MAX_EMAIL_LENGTH) {
            throw new ApiException(400, "Username or email must not exceed " + AuthService.MAX_EMAIL_LENGTH + " characters.");
        }
        if (req.getPassword().length() > AuthService.MAX_PASSWORD_LENGTH) {
            throw new ApiException(400, "Password must not exceed " + AuthService.MAX_PASSWORD_LENGTH + " characters.");
        }

        User authenticated = authService.login(req.getUsernameOrEmail(), req.getPassword());
        if (authenticated == null) {
            throw new ApiException(401, "Invalid credentials.");
        }

        AuthResponse response = buildAuthResponse(authenticated);
        HttpHelper.sendJson(exchange, 200, response);
    }

    private AuthResponse buildAuthResponse(User user) {
        String role = user.getRole();
        if (!"CUSTOMER".equals(role) && !"PHARMACY".equals(role)) {
            throw new ApiException(403, "Unsupported account role.");
        }
        String token = tokenService.generateToken(user.getUserId(), role);
        return new AuthResponse(token, tokenService.getTtlSeconds(), UserDto.fromUser(user));
    }

    private ApiException mapValidationOrDuplicateException(IllegalArgumentException e) {
        String msg = (e.getMessage() == null) ? "Invalid request." : e.getMessage();
        String lower = msg.toLowerCase();
        if (lower.contains("already registered") || lower.contains("already exists")) {
            return new ApiException(409, msg);
        }
        return new ApiException(400, msg);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
