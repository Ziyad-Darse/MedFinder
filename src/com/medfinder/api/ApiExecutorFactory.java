package com.medfinder.api;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Factory and lifecycle helpers for the MedFinder API server's bounded ThreadPoolExecutor.
 */
public final class ApiExecutorFactory {

    private static final Logger LOGGER = Logger.getLogger(ApiExecutorFactory.class.getName());
    private static final ThreadLocal<Boolean> API_WORKER_THREAD = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private ApiExecutorFactory() {
    }

    /**
     * Returns true if the current thread is a worker thread created by ApiExecutorFactory.
     */
    public static boolean isApiWorkerThread() {
        return Boolean.TRUE.equals(API_WORKER_THREAD.get());
    }

    /**
     * Creates a bounded ThreadPoolExecutor with named non-daemon worker threads,
     * a fixed worker count, a bounded ArrayBlockingQueue, and a safe non-throwing
     * RejectedExecutionHandler.
     */
    public static ThreadPoolExecutor createBoundedExecutor(int poolSize, int maxQueuedRequests) {
        return createBoundedExecutor(poolSize, maxQueuedRequests, null);
    }

    /**
     * Creates a bounded ThreadPoolExecutor with an optional custom RejectedExecutionHandler
     * (useful for deterministic testing).
     */
    public static ThreadPoolExecutor createBoundedExecutor(
            int poolSize,
            int maxQueuedRequests,
            RejectedExecutionHandler customRejectionHandler) {
        if (poolSize <= 0) {
            throw new IllegalArgumentException("API_THREAD_POOL_SIZE must be greater than 0.");
        }
        if (maxQueuedRequests <= 0) {
            throw new IllegalArgumentException("API_MAX_QUEUED_REQUESTS must be greater than 0.");
        }

        ThreadFactory threadFactory = new NamedThreadFactory("medfinder-api-");
        RejectedExecutionHandler rejectionHandler = (customRejectionHandler != null)
                ? customRejectionHandler
                : new SafeOverloadRejectionHandler();

        return new ThreadPoolExecutor(
                poolSize,
                poolSize,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(maxQueuedRequests),
                threadFactory,
                rejectionHandler
        );
    }

    /**
     * Gracefully shuts down an ExecutorService, waiting up to graceSeconds before forcing shutdownNow().
     * Preserves thread interruption status if interrupted while waiting.
     */
    public static void shutdownGracefully(ExecutorService executor, long graceSeconds) {
        if (executor == null || executor.isTerminated()) {
            return;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(Math.max(0L, graceSeconds), TimeUnit.SECONDS)) {
                executor.shutdownNow();
                executor.awaitTermination(2L, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        private final String prefix;
        private final AtomicInteger counter = new AtomicInteger(1);

        private NamedThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable r) {
            Runnable wrapped = () -> {
                API_WORKER_THREAD.set(Boolean.TRUE);
                try {
                    r.run();
                } finally {
                    API_WORKER_THREAD.remove();
                }
            };
            Thread thread = new Thread(wrapped, prefix + counter.getAndIncrement());
            thread.setDaemon(false);
            return thread;
        }
    }

    /**
     * Handles executor saturation safely:
     * - If the executor is already shutting down, rejects without executing new work.
     * - Otherwise, executes on the caller thread so ApiServer's non-blocking Semaphore
     *   concurrency gate can immediately return HTTP 503 instead of leaving exchanges hanging.
     */
    private static final class SafeOverloadRejectionHandler implements RejectedExecutionHandler {
        @Override
        public void rejectedExecution(Runnable r, ThreadPoolExecutor executor) {
            if (executor.isShutdown()) {
                LOGGER.log(Level.WARNING, "MedFinder API executor is shutting down; rejecting incoming task.");
                return;
            }
            LOGGER.log(Level.WARNING, "MedFinder API executor queue saturated; delegating to caller gate.");
            r.run();
        }
    }
}
