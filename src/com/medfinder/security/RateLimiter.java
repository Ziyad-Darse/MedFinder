package com.medfinder.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/**
 * Thread-safe, in-memory sliding-window rate limiter keyed by client/category identifier.
 * Uses a monotonic clock (System.nanoTime by default) and per-bucket locking so unrelated
 * clients do not block each other.
 */
public class RateLimiter {

    private static final int CLEANUP_REQUEST_INTERVAL = 256;
    private static final int MAX_BUCKETS_BEFORE_CLEANUP = 10_000;

    private final int maxRequests;
    private final long windowNanos;
    private final LongSupplier nanoTimeSource;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger requestCounter = new AtomicInteger(0);

    public RateLimiter(int maxRequests, long windowSeconds) {
        this(maxRequests, windowSeconds, System::nanoTime);
    }

    public RateLimiter(int maxRequests, long windowSeconds, LongSupplier nanoTimeSource) {
        if (maxRequests <= 0) {
            throw new IllegalArgumentException("Rate limit maxRequests must be greater than 0.");
        }
        if (windowSeconds <= 0) {
            throw new IllegalArgumentException("Rate limit windowSeconds must be greater than 0.");
        }
        if (nanoTimeSource == null) {
            throw new IllegalArgumentException("nanoTimeSource cannot be null.");
        }
        this.maxRequests = maxRequests;
        this.windowNanos = TimeUnit.SECONDS.toNanos(windowSeconds);
        this.nanoTimeSource = nanoTimeSource;
    }

    public int getMaxRequests() {
        return maxRequests;
    }

    public long getWindowSeconds() {
        return TimeUnit.NANOSECONDS.toSeconds(windowNanos);
    }

    public int getTrackedKeyCount() {
        return buckets.size();
    }

    /**
     * Attempts to consume one request slot for the given key.
     */
    public RateLimitResult tryAcquire(String key) {
        if (key == null || key.trim().isEmpty()) {
            throw new IllegalArgumentException("Rate limiter key cannot be null or blank.");
        }

        long nowNanos = nanoTimeSource.getAsLong();
        if (requestCounter.incrementAndGet() % CLEANUP_REQUEST_INTERVAL == 0
                || buckets.size() > MAX_BUCKETS_BEFORE_CLEANUP) {
            cleanupExpiredEntries(nowNanos);
        }

        while (true) {
            Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(nowNanos));
            synchronized (bucket) {
                // Ensure the bucket was not concurrently removed by cleanup before we locked it
                if (buckets.get(key) != bucket) {
                    continue;
                }
                return bucket.tryAcquire(nowNanos, windowNanos, maxRequests);
            }
        }
    }

    /**
     * Removes inactive buckets whose latest activity is older than the configured window.
     * Safe to call concurrently with tryAcquire().
     */
    public int cleanupExpiredEntries() {
        return cleanupExpiredEntries(nanoTimeSource.getAsLong());
    }

    private int cleanupExpiredEntries(long nowNanos) {
        int removed = 0;
        for (String key : buckets.keySet()) {
            Bucket after = buckets.computeIfPresent(key, (k, bucket) -> {
                synchronized (bucket) {
                    return bucket.isExpired(nowNanos, windowNanos) ? null : bucket;
                }
            });
            if (after == null) {
                removed++;
            }
        }
        return removed;
    }

    public static final class RateLimitResult {
        private final boolean allowed;
        private final long retryAfterSeconds;

        private RateLimitResult(boolean allowed, long retryAfterSeconds) {
            this.allowed = allowed;
            this.retryAfterSeconds = retryAfterSeconds;
        }

        public static RateLimitResult allowed() {
            return new RateLimitResult(true, 0L);
        }

        public static RateLimitResult rejected(long retryAfterSeconds) {
            return new RateLimitResult(false, Math.max(1L, retryAfterSeconds));
        }

        public boolean isAllowed() {
            return allowed;
        }

        public long getRetryAfterSeconds() {
            return retryAfterSeconds;
        }
    }

    private static final class Bucket {
        private final Deque<Long> timestamps = new ArrayDeque<>();
        private long lastSeenNanos;

        private Bucket(long nowNanos) {
            this.lastSeenNanos = nowNanos;
        }

        private RateLimitResult tryAcquire(long nowNanos, long windowNanos, int maxRequests) {
            evictExpired(nowNanos, windowNanos);
            lastSeenNanos = nowNanos;

            if (timestamps.size() < maxRequests) {
                timestamps.addLast(nowNanos);
                return RateLimitResult.allowed();
            }

            long oldestNanos = timestamps.peekFirst();
            long remainingNanos = Math.max(1L, windowNanos - (nowNanos - oldestNanos));
            long retryAfterSeconds = (remainingNanos + 999_999_999L) / 1_000_000_000L;
            return RateLimitResult.rejected(retryAfterSeconds);
        }

        private boolean isExpired(long nowNanos, long windowNanos) {
            evictExpired(nowNanos, windowNanos);
            return timestamps.isEmpty() && (nowNanos - lastSeenNanos) >= windowNanos;
        }

        private void evictExpired(long nowNanos, long windowNanos) {
            while (!timestamps.isEmpty() && (nowNanos - timestamps.peekFirst()) >= windowNanos) {
                timestamps.removeFirst();
            }
        }
    }
}
