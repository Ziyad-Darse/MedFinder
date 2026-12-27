package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.api.ApiExecutorFactory;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ApiExecutorTest {

    @Test
    void enforcesThreadCountQueueBoundAndThreadNaming() throws Exception {
        AtomicInteger rejectedCount = new AtomicInteger(0);
        ThreadPoolExecutor executor = ApiExecutorFactory.createBoundedExecutor(
                2, 2, (r, pool) -> rejectedCount.incrementAndGet());

        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<String> threadName = new AtomicReference<>();
        AtomicBoolean isDaemon = new AtomicBoolean(true);

        try {
            // 2 active + 2 queued = 4 accepted; 5th rejected immediately without hanging
            for (int i = 0; i < 4; i++) {
                executor.execute(() -> {
                    assertTrue(ApiExecutorFactory.isApiWorkerThread());
                    threadName.compareAndSet(null, Thread.currentThread().getName());
                    isDaemon.set(Thread.currentThread().isDaemon());
                    started.countDown();
                    try {
                        release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertEquals(2, executor.getPoolSize());
            assertEquals(2, executor.getQueue().size());

            // 5th task is rejected
            executor.execute(() -> {});
            assertEquals(1, rejectedCount.get());
            assertTrue(threadName.get().startsWith("medfinder-api-"));
            assertFalse(isDaemon.get());
        } finally {
            release.countDown();
            ApiExecutorFactory.shutdownGracefully(executor, 5);
        }

        assertTrue(executor.isTerminated());
        // Repeated shutdown is safe
        ApiExecutorFactory.shutdownGracefully(executor, 5);
        assertTrue(executor.isTerminated());
    }

    @Test
    void rejectsInvalidExecutorConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> ApiExecutorFactory.createBoundedExecutor(0, 10));
        assertThrows(IllegalArgumentException.class, () -> ApiExecutorFactory.createBoundedExecutor(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> ApiExecutorFactory.createBoundedExecutor(2, 0));
        assertThrows(IllegalArgumentException.class, () -> ApiExecutorFactory.createBoundedExecutor(2, -5));
    }

    @Test
    void interruptedShutdownPreservesInterruptedStatus() throws Exception {
        ThreadPoolExecutor executor = ApiExecutorFactory.createBoundedExecutor(1, 1);
        CountDownLatch taskStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            executor.execute(() -> {
                taskStarted.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(taskStarted.await(2, TimeUnit.SECONDS));

            Thread.currentThread().interrupt();
            ApiExecutorFactory.shutdownGracefully(executor, 5);
            assertTrue(Thread.interrupted()); // Clears and verifies interrupt flag was preserved
        } finally {
            release.countDown();
            ApiExecutorFactory.shutdownGracefully(executor, 2);
        }
    }

    @Test
    void defaultRejectionHandlerRunsFallbackWhenActiveAndRejectsAfterShutdown() throws Exception {
        ThreadPoolExecutor executor = ApiExecutorFactory.createBoundedExecutor(1, 1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean fallbackRan = new AtomicBoolean(false);
        AtomicBoolean afterShutdownRan = new AtomicBoolean(false);

        try {
            // Occupy worker 1 and queue slot 1
            executor.execute(() -> {
                started.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(started.await(2, TimeUnit.SECONDS));
            executor.execute(() -> {}); // occupies queue

            // 3rd task triggers SafeOverloadRejectionHandler -> runs on caller thread when active
            assertFalse(ApiExecutorFactory.isApiWorkerThread());
            AtomicBoolean callerWasWorker = new AtomicBoolean(true);
            executor.execute(() -> {
                callerWasWorker.set(ApiExecutorFactory.isApiWorkerThread());
                fallbackRan.set(true);
            });
            assertTrue(fallbackRan.get());
            assertFalse(callerWasWorker.get());
        } finally {
            release.countDown();
            ApiExecutorFactory.shutdownGracefully(executor, 5);
        }

        // After shutdown, rejected task must NOT execute
        executor.execute(() -> afterShutdownRan.set(true));
        assertFalse(afterShutdownRan.get());
    }
}
