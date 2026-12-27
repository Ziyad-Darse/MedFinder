package com.medfinder.api;

import com.medfinder.config.DatabaseConnection;
import com.medfinder.controller.AuthController;
import com.medfinder.controller.InventoryController;
import com.medfinder.controller.ReservationController;
import com.medfinder.controller.SearchController;
import com.medfinder.exception.ApiException;
import com.medfinder.repository.CustomerRepository;
import com.medfinder.repository.InventoryRepository;
import com.medfinder.repository.MedicineRepository;
import com.medfinder.repository.PharmacyRepository;
import com.medfinder.repository.ReservationRepository;
import com.medfinder.repository.UserRepository;
import com.medfinder.security.RateLimiter;
import com.medfinder.security.TokenService;
import com.medfinder.service.AuthService;
import com.medfinder.service.InventoryService;
import com.medfinder.service.ReservationService;
import com.medfinder.service.SearchService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;

public class ApiServer {

    private static final String DEFAULT_HOST = "127.0.0.1";
    private static final int DEFAULT_PORT = 8080;
    private static final long DEFAULT_TTL_SECONDS = 3600L;
    private static final int DEFAULT_LOGIN_RATE_LIMIT = 5;
    private static final long DEFAULT_LOGIN_RATE_WINDOW_SECONDS = 900L;
    private static final int DEFAULT_REGISTRATION_RATE_LIMIT = 5;
    private static final long DEFAULT_REGISTRATION_RATE_WINDOW_SECONDS = 900L;
    private static final int DEFAULT_THREAD_POOL_SIZE = 10;
    private static final int DEFAULT_MAX_QUEUED_REQUESTS = 100;
    private static final long DEFAULT_SHUTDOWN_GRACE_SECONDS = 10L;

    private final String host;
    private final int requestedPort;
    private final AuthController authController;
    private final SearchController searchController;
    private final ReservationController reservationController;
    private final InventoryController inventoryController;
    private final RateLimiter loginRateLimiter;
    private final RateLimiter registrationRateLimiter;
    private final int threadPoolSize;
    private final int maxQueuedRequests;
    private final long shutdownGraceSeconds;
    private final Semaphore activeRequestPermits;

    private HttpServer server;
    private ExecutorService executor;

    public ApiServer() {
        this(
                resolveHost(),
                resolvePort(),
                loadTokenSecretBytes(),
                parsePositiveLong(getConfigValue("API_TOKEN_TTL_SECONDS", String.valueOf(DEFAULT_TTL_SECONDS)),
                        "API_TOKEN_TTL_SECONDS"),
                new RateLimiter(
                        parsePositiveInt(getConfigValue("API_LOGIN_RATE_LIMIT",
                                String.valueOf(DEFAULT_LOGIN_RATE_LIMIT)), "API_LOGIN_RATE_LIMIT"),
                        parsePositiveLong(getConfigValue("API_LOGIN_RATE_WINDOW_SECONDS",
                                String.valueOf(DEFAULT_LOGIN_RATE_WINDOW_SECONDS)), "API_LOGIN_RATE_WINDOW_SECONDS")
                ),
                new RateLimiter(
                        parsePositiveInt(getConfigValue("API_REGISTRATION_RATE_LIMIT",
                                String.valueOf(DEFAULT_REGISTRATION_RATE_LIMIT)), "API_REGISTRATION_RATE_LIMIT"),
                        parsePositiveLong(getConfigValue("API_REGISTRATION_RATE_WINDOW_SECONDS",
                                String.valueOf(DEFAULT_REGISTRATION_RATE_WINDOW_SECONDS)), "API_REGISTRATION_RATE_WINDOW_SECONDS")
                ),
                parsePositiveInt(getConfigValue("API_THREAD_POOL_SIZE",
                        String.valueOf(DEFAULT_THREAD_POOL_SIZE)), "API_THREAD_POOL_SIZE"),
                parsePositiveInt(getConfigValue("API_MAX_QUEUED_REQUESTS",
                        String.valueOf(DEFAULT_MAX_QUEUED_REQUESTS)), "API_MAX_QUEUED_REQUESTS"),
                parseNonNegativeLong(getConfigValue("API_SHUTDOWN_GRACE_SECONDS",
                        String.valueOf(DEFAULT_SHUTDOWN_GRACE_SECONDS)), "API_SHUTDOWN_GRACE_SECONDS")
        );
    }

    public ApiServer(String host, int port, byte[] tokenSecretBytes, long tokenTtlSeconds) {
        this(
                host,
                port,
                tokenSecretBytes,
                tokenTtlSeconds,
                new RateLimiter(DEFAULT_LOGIN_RATE_LIMIT, DEFAULT_LOGIN_RATE_WINDOW_SECONDS),
                new RateLimiter(DEFAULT_REGISTRATION_RATE_LIMIT, DEFAULT_REGISTRATION_RATE_WINDOW_SECONDS),
                DEFAULT_THREAD_POOL_SIZE,
                DEFAULT_MAX_QUEUED_REQUESTS,
                DEFAULT_SHUTDOWN_GRACE_SECONDS
        );
    }

    public ApiServer(String host, int port, byte[] tokenSecretBytes, long tokenTtlSeconds,
                     RateLimiter loginRateLimiter, RateLimiter registrationRateLimiter) {
        this(
                host,
                port,
                tokenSecretBytes,
                tokenTtlSeconds,
                loginRateLimiter,
                registrationRateLimiter,
                DEFAULT_THREAD_POOL_SIZE,
                DEFAULT_MAX_QUEUED_REQUESTS,
                DEFAULT_SHUTDOWN_GRACE_SECONDS
        );
    }

    public ApiServer(String host, int port, byte[] tokenSecretBytes, long tokenTtlSeconds,
                     RateLimiter loginRateLimiter, RateLimiter registrationRateLimiter,
                     int threadPoolSize, int maxQueuedRequests, long shutdownGraceSeconds) {
        if (host == null || host.trim().isEmpty()) {
            throw new IllegalArgumentException("API_HOST cannot be null or blank.");
        }
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("API_PORT must be between 0 and 65535.");
        }
        if (loginRateLimiter == null) {
            throw new IllegalArgumentException("Login RateLimiter cannot be null.");
        }
        if (registrationRateLimiter == null) {
            throw new IllegalArgumentException("Registration RateLimiter cannot be null.");
        }
        if (threadPoolSize <= 0) {
            throw new IllegalArgumentException("API_THREAD_POOL_SIZE must be greater than 0.");
        }
        if (maxQueuedRequests <= 0) {
            throw new IllegalArgumentException("API_MAX_QUEUED_REQUESTS must be greater than 0.");
        }
        if (shutdownGraceSeconds < 0) {
            throw new IllegalArgumentException("API_SHUTDOWN_GRACE_SECONDS cannot be negative.");
        }
        this.host = host.trim();
        this.requestedPort = port;
        this.loginRateLimiter = loginRateLimiter;
        this.registrationRateLimiter = registrationRateLimiter;
        this.threadPoolSize = threadPoolSize;
        this.maxQueuedRequests = maxQueuedRequests;
        this.shutdownGraceSeconds = shutdownGraceSeconds;
        this.activeRequestPermits = new Semaphore(threadPoolSize);

        // Shared repositories
        UserRepository userRepository = new UserRepository();
        CustomerRepository customerRepository = new CustomerRepository();
        PharmacyRepository pharmacyRepository = new PharmacyRepository();
        MedicineRepository medicineRepository = new MedicineRepository();
        InventoryRepository inventoryRepository = new InventoryRepository();
        ReservationRepository reservationRepository = new ReservationRepository();

        // Shared services
        AuthService authService = new AuthService(userRepository, customerRepository, pharmacyRepository);
        SearchService searchService = new SearchService(inventoryRepository);
        InventoryService inventoryService = new InventoryService(
                medicineRepository, inventoryRepository, pharmacyRepository);
        ReservationService reservationService = new ReservationService(
                reservationRepository, customerRepository, pharmacyRepository, inventoryRepository);

        // Shared security & controllers
        TokenService tokenService = new TokenService(tokenSecretBytes, tokenTtlSeconds);
        this.authController = new AuthController(authService, tokenService);
        this.searchController = new SearchController(searchService);
        this.inventoryController = new InventoryController(
                inventoryService, pharmacyRepository, tokenService);
        this.reservationController = new ReservationController(
                reservationService, pharmacyRepository, tokenService);
    }

    /**
     * Starts the HTTP server and registers all MedFinder API routes.
     */
    public synchronized void start() throws IOException {
        if (server != null) {
            return;
        }
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(host, requestedPort), 0);
        int executorThreads = (threadPoolSize > Integer.MAX_VALUE - 2) ? threadPoolSize : threadPoolSize + 2;
        ThreadPoolExecutor pool = ApiExecutorFactory.createBoundedExecutor(executorThreads, maxQueuedRequests);
        httpServer.setExecutor(pool);

        registerRoutes(httpServer);
        httpServer.start();

        this.server = httpServer;
        this.executor = pool;
    }

    /**
     * Gracefully stops the HTTP server and shuts down its bounded worker thread pool.
     * Safe to call multiple times.
     */
    public synchronized void stop() {
        if (server != null) {
            int delay = (int) Math.min(Integer.MAX_VALUE, shutdownGraceSeconds);
            server.stop(delay);
            server = null;
        }
        if (executor != null) {
            ApiExecutorFactory.shutdownGracefully(executor, shutdownGraceSeconds);
            executor = null;
        }
    }

    public int getPort() {
        if (server == null) {
            return requestedPort;
        }
        return server.getAddress().getPort();
    }

    public String getHost() {
        return host;
    }

    private void registerRoutes(HttpServer httpServer) {
        // Health check
        httpServer.createContext("/api/health", wrapWithConcurrencyGate(this::handleHealth));

        // Authentication endpoints (rate-limited per client IP and route category)
        httpServer.createContext("/api/auth/register/customer",
                wrapWithConcurrencyGate(wrapWithRateLimit("register_customer", registrationRateLimiter, authController)));
        httpServer.createContext("/api/auth/register/pharmacy",
                wrapWithConcurrencyGate(wrapWithRateLimit("register_pharmacy", registrationRateLimiter, authController)));
        httpServer.createContext("/api/auth/login",
                wrapWithConcurrencyGate(wrapWithRateLimit("login", loginRateLimiter, authController)));

        // Medicine search & catalog endpoints
        httpServer.createContext("/api/medicines/search", wrapWithConcurrencyGate(searchController));
        httpServer.createContext("/api/medicines/category", wrapWithConcurrencyGate(searchController));
        httpServer.createContext("/api/medicines/available", wrapWithConcurrencyGate(searchController));
        httpServer.createContext("/api/medicines/compare", wrapWithConcurrencyGate(searchController));
        httpServer.createContext("/api/medicines/nearby", wrapWithConcurrencyGate(searchController));
        httpServer.createContext("/api/medicines/catalog", wrapWithConcurrencyGate(inventoryController));

        // Pharmacy inventory management endpoints
        httpServer.createContext("/api/pharmacy/inventory", wrapWithConcurrencyGate(inventoryController));

        // Reservation endpoints (handles /api/reservations, /customer, /pharmacy, and /{id}...)
        httpServer.createContext("/api/reservations/customer", wrapWithConcurrencyGate(reservationController));
        httpServer.createContext("/api/reservations/pharmacy", wrapWithConcurrencyGate(reservationController));
        httpServer.createContext("/api/reservations", wrapWithConcurrencyGate(reservationController));

        // Optional subclass/test routes
        registerAdditionalRoutes(httpServer);

        // Fallback 404 handler for any unknown route
        httpServer.createContext("/", wrapWithConcurrencyGate(this::handleNotFound));
    }

    protected void registerAdditionalRoutes(HttpServer httpServer) {
        // Hook for tests to register controlled routes without altering production endpoints
    }

    public int getQueuedTaskCount() {
        if (executor instanceof ThreadPoolExecutor) {
            return ((ThreadPoolExecutor) executor).getQueue().size();
        }
        return 0;
    }

    protected final HttpHandler wrapWithConcurrencyGate(HttpHandler delegate) {
        return exchange -> {
            if (!ApiExecutorFactory.isApiWorkerThread() || !activeRequestPermits.tryAcquire()) {
                try {
                    HttpHelper.sendServiceUnavailable(exchange);
                } catch (Exception e) {
                    exchange.close();
                }
                return;
            }
            try {
                delegate.handle(exchange);
            } finally {
                activeRequestPermits.release();
            }
        };
    }

    private HttpHandler wrapWithRateLimit(String category, RateLimiter limiter, HttpHandler delegate) {
        return exchange -> {
            String method = exchange.getRequestMethod();
            if ("POST".equalsIgnoreCase(method)) {
                String clientIp = HttpHelper.resolveClientIp(exchange);
                RateLimiter.RateLimitResult result = limiter.tryAcquire(category + ":" + clientIp);
                if (!result.isAllowed()) {
                    HttpHelper.sendTooManyRequests(exchange, result.getRetryAfterSeconds());
                    return;
                }
            }
            delegate.handle(exchange);
        };
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if ("OPTIONS".equalsIgnoreCase(method)) {
                HttpHelper.sendEmpty(exchange, 204);
                return;
            }
            if (!"GET".equalsIgnoreCase(method)) {
                throw new ApiException(405, "Method not allowed. Use GET.");
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("status", "UP");
            payload.put("service", "MedFinder API");
            payload.put("timestamp", Instant.now().toString());
            HttpHelper.sendJson(exchange, 200, payload);
        } catch (Exception e) {
            HttpHelper.handleException(exchange, e);
        }
    }

    private void handleNotFound(HttpExchange exchange) throws IOException {
        try {
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                HttpHelper.sendEmpty(exchange, 204);
                return;
            }
            throw new ApiException(404, "Endpoint not found.");
        } catch (Exception e) {
            HttpHelper.handleException(exchange, e);
        }
    }

    /**
     * Verifies database connectivity at startup without exposing credentials.
     */
    public static void verifyDatabaseConnectivity() throws SQLException {
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("SELECT 1");
        }
    }

    public static void main(String[] args) {
        try {
            ApiServer apiServer = new ApiServer();
            verifyDatabaseConnectivity();
            apiServer.start();
            Runtime.getRuntime().addShutdownHook(new Thread(apiServer::stop));
            System.out.println("MedFinder API server listening on http://"
                    + apiServer.getHost() + ":" + apiServer.getPort());
        } catch (IllegalStateException | IllegalArgumentException e) {
            System.err.println("Startup configuration error: " + e.getMessage());
            System.exit(1);
        } catch (SQLException e) {
            System.err.println("Startup failed: unable to connect to the database.");
            System.exit(1);
        } catch (IOException e) {
            System.err.println("Startup failed: unable to bind HTTP server (" + e.getMessage() + ").");
            System.exit(1);
        }
    }

    private static byte[] loadTokenSecretBytes() {
        String secret = getConfigValue("API_TOKEN_SECRET", null);
        if (secret == null || secret.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Missing API_TOKEN_SECRET. Set it as an environment variable or in a local .env file.");
        }
        return secret.trim().getBytes(StandardCharsets.UTF_8);
    }

    private static String resolveHost() {
        String explicitHost = getConfigValue("API_HOST", null);
        if (explicitHost != null) {
            return explicitHost;
        }
        String hostedPort = getConfigValue("PORT", null);
        return (hostedPort != null) ? "0.0.0.0" : DEFAULT_HOST;
    }

    private static int resolvePort() {
        String hostedPort = getConfigValue("PORT", null);
        if (hostedPort != null) {
            return parsePort(hostedPort, "PORT");
        }
        return parsePort(getConfigValue("API_PORT", String.valueOf(DEFAULT_PORT)), "API_PORT");
    }

    private static int parsePort(String rawPort, String key) {
        try {
            int port = Integer.parseInt(rawPort.trim());
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException(key + " must be between 1 and 65535.");
            }
            return port;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a valid integer.");
        }
    }

    private static int parsePositiveInt(String rawValue, String key) {
        try {
            int val = Integer.parseInt(rawValue.trim());
            if (val <= 0) {
                throw new IllegalArgumentException(key + " must be greater than 0.");
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a valid integer.");
        }
    }

    private static long parsePositiveLong(String rawValue, String key) {
        try {
            long val = Long.parseLong(rawValue.trim());
            if (val <= 0) {
                throw new IllegalArgumentException(key + " must be greater than 0.");
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a valid integer.");
        }
    }

    private static long parseNonNegativeLong(String rawValue, String key) {
        try {
            long val = Long.parseLong(rawValue.trim());
            if (val < 0) {
                throw new IllegalArgumentException(key + " cannot be negative.");
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a valid integer.");
        }
    }

    private static String getConfigValue(String key, String defaultValue) {
        String env = System.getenv(key);
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        Map<String, String> dotEnv = loadDotEnv();
        String fileVal = dotEnv.get(key);
        if (fileVal != null && !fileVal.trim().isEmpty()) {
            return fileVal.trim();
        }
        return defaultValue;
    }

    private static Map<String, String> loadDotEnv() {
        Map<String, String> values = new HashMap<>();
        Path envPath = Paths.get(".env");
        if (!Files.exists(envPath)) {
            return values;
        }
        try {
            List<String> lines = Files.readAllLines(envPath);
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                String val = line.substring(eq + 1).trim();
                if (val.length() >= 2 &&
                        ((val.startsWith("\"") && val.endsWith("\""))
                        || (val.startsWith("'") && val.endsWith("'")))) {
                    val = val.substring(1, val.length() - 1);
                }
                values.put(key, val);
            }
        } catch (IOException ignored) {
            // Return whatever was parsed
        }
        return values;
    }
}
