package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.security.RateLimiter;
import com.medfinder.security.RateLimiter.RateLimitResult;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    @Test
    void allowsWithinLimitRejectsExcessAndAllowsAfterWindowExpires() {
        AtomicLong clock = new AtomicLong(1_000_000_000_000L);
        RateLimiter limiter = new RateLimiter(3, 60, clock::get);

        assertTrue(limiter.tryAcquire("login:10.0.0.1").isAllowed());
        assertTrue(limiter.tryAcquire("login:10.0.0.1").isAllowed());
        assertTrue(limiter.tryAcquire("login:10.0.0.1").isAllowed());

        RateLimitResult rejected = limiter.tryAcquire("login:10.0.0.1");
        assertFalse(rejected.isAllowed());
        assertEquals(60L, rejected.getRetryAfterSeconds());

        // Advance past 60s window
        clock.addAndGet(TimeUnit.SECONDS.toNanos(61));
        assertTrue(limiter.tryAcquire("login:10.0.0.1").isAllowed());
    }

    @Test
    void isolatesDifferentClientIpsAndCategories() {
        AtomicLong clock = new AtomicLong(1_000_000_000_000L);
        RateLimiter limiter = new RateLimiter(2, 60, clock::get);

        assertTrue(limiter.tryAcquire("login:10.0.0.1").isAllowed());
        assertTrue(limiter.tryAcquire("login:10.0.0.1").isAllowed());
        assertFalse(limiter.tryAcquire("login:10.0.0.1").isAllowed());

        // Different IP is independent
        assertTrue(limiter.tryAcquire("login:10.0.0.2").isAllowed());
        // Different category on same IP is independent
        assertTrue(limiter.tryAcquire("register_customer:10.0.0.1").isAllowed());
    }

    @Test
    void concurrentRequestsCannotExceedConfiguredAllowance() throws Exception {
        RateLimiter limiter = new RateLimiter(5, 60);
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger allowedCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> {
                    ready.countDown();
                    start.await();
                    if (limiter.tryAcquire("login:127.0.0.1").isAllowed()) {
                        allowedCount.incrementAndGet();
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = new ArrayList<>();
            for (Callable<Void> task : tasks) {
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();
            for (Future<Void> future : futures) {
                future.get();
            }

            assertEquals(5, allowedCount.get());
            assertEquals(threads - 5, rejectedCount.get());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectsInvalidConfigurationAndInvalidKeys() {
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(0, 60));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(-1, 60));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(5, 0));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(5, -10));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(5, 60, null));

        RateLimiter limiter = new RateLimiter(5, 60);
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire(null));
        assertThrows(IllegalArgumentException.class, () -> limiter.tryAcquire("   "));
    }

    @Test
    void cleansUpInactiveEntriesSafelyEvenUnderConcurrency() throws Exception {
        AtomicLong clock = new AtomicLong(1_000_000_000_000L);
        RateLimiter limiter = new RateLimiter(3, 10, clock::get);

        limiter.tryAcquire("login:10.0.0.1");
        limiter.tryAcquire("login:10.0.0.2");
        assertEquals(2, limiter.getTrackedKeyCount());

        // Not expired yet
        clock.addAndGet(TimeUnit.SECONDS.toNanos(5));
        assertEquals(0, limiter.cleanupExpiredEntries());
        assertEquals(2, limiter.getTrackedKeyCount());

        // Expired after 10s
        clock.addAndGet(TimeUnit.SECONDS.toNanos(6));
        assertEquals(2, limiter.cleanupExpiredEntries());
        assertEquals(0, limiter.getTrackedKeyCount());

        // Concurrent tryAcquire + cleanupExpiredEntries does not throw or corrupt state
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    for (int j = 0; j < 50; j++) {
                        limiter.tryAcquire("login:10.0.1." + (idx + (j % 5)));
                        if (j % 10 == 0) {
                            limiter.cleanupExpiredEntries();
                        }
                    }
                }));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
