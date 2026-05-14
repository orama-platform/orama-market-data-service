package io.orama.marketdata.common.concurrent;

import java.time.Duration;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static io.orama.marketdata.common.validation.DomainChecks.nonNull;
import static io.orama.marketdata.common.validation.DomainChecks.notBlank;
import static io.orama.marketdata.common.validation.DomainChecks.positive;

public class LeaseHeartBeat implements AutoCloseable {

    private final ScheduledThreadPoolExecutor scheduler;
    private final long heartbeatIntervalInNanos;
    private final long maxFetchDurationInNanos;

    public LeaseHeartBeat(
        int parallelism,
        String threadNamePrefix,
        Duration heartbeatInterval,
        Duration maxFetchDuration
    ) {
        positive(parallelism, "parallelism");
        notBlank(threadNamePrefix, "threadNamePrefix");
        positive(heartbeatInterval, "heartbeatInterval");
        positive(maxFetchDuration, "maxFetchDuration");

        this.heartbeatIntervalInNanos = heartbeatInterval.toNanos();
        this.maxFetchDurationInNanos = maxFetchDuration.toNanos();

        this.scheduler = new ScheduledThreadPoolExecutor(
            parallelism,
            Thread.ofPlatform()
                .daemon(true)
                .name(threadNamePrefix, 0)
                .factory()
        );
        scheduler.setRemoveOnCancelPolicy(true);
        scheduler.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        scheduler.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
    }

    public Handle start(String description, Runnable renewLease) {
        notBlank(description, "description");
        nonNull(renewLease, "renewLease");

        Handle handle = new Handle(description, renewLease, Thread.currentThread());
        synchronized (handle) {
            handle.future = scheduler.scheduleWithFixedDelay(
                handle::tick,
                heartbeatIntervalInNanos,
                heartbeatIntervalInNanos,
                TimeUnit.NANOSECONDS
            );
        }

        return handle;
    }

    @Override
    public void close() {
        scheduler.shutdown();
    }

    public final class Handle implements AutoCloseable {
        private final String description;
        private final Runnable renewLease;
        private final Thread fetchThread;
        private final long startAt = System.nanoTime();

        private ScheduledFuture<?> future;
        private boolean stopped;
        private RuntimeException failure;

        private Handle(
            String description,
            Runnable renewLease,
            Thread fetchThread
        ) {
            this.description = description;
            this.renewLease = renewLease;
            this.fetchThread = fetchThread;
        }

        private synchronized void tick() {
            if (stopped) return;

            try {
                ensureWithinDeadline();
                renewLease.run();
                ensureWithinDeadline();
            } catch (RuntimeException e) {
                failure = e;
                stopped = true;
                future.cancel(false);
                fetchThread.interrupt();
            }
        }

        private void ensureWithinDeadline() {
            if (System.nanoTime() - startAt >= maxFetchDurationInNanos)
                throw new IllegalStateException("Max fetch duration exceeded for " + description);
        }

        public synchronized void finishFetch() {
            close();
            if (failure != null) throw failure;

            checkFetchState();
            renewLease.run();
            checkFetchState();
        }

        private void checkFetchState() {
            if (Thread.currentThread().isInterrupted())
                throw new IllegalStateException("Fetch interrupted for " + description);

            ensureWithinDeadline();
        }

        @Override
        public synchronized void close() {
            stopped = true;
            future.cancel(false);
        }
    }
}
