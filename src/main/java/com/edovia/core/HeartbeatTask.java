package com.edovia.core;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Sends heartbeats on a background thread, so the game loop never waits on the network.
 *
 * <p>Create one with {@link EdoviaClient#startHeartbeats(IntSupplier)} or, for more control,
 * {@link EdoviaClient#heartbeats()}:
 *
 * <pre>{@code
 * HeartbeatTask task = edovia.heartbeats()
 *         .heartbeat(() -> Heartbeat.of(world.getPlayers().size()).withMaxPlayers(2000))
 *         .every(Duration.ofSeconds(30))
 *         .onError(error -> logger.warn("Edovia heartbeat failed", error))
 *         .start();
 *
 * // On shutdown:
 * task.stop();
 * }</pre>
 *
 * <p>The thread is a daemon thread, so it never keeps the JVM alive. A failed heartbeat is reported
 * to the error handler and the task keeps going.
 */
public final class HeartbeatTask {

    /** How often heartbeats are sent unless you choose otherwise. */
    public static final Duration DEFAULT_INTERVAL = Duration.ofSeconds(60);

    /** The shortest interval allowed, to stay well inside the API's rate limit. */
    public static final Duration MIN_INTERVAL = Duration.ofSeconds(10);

    private static final System.Logger LOGGER = System.getLogger("com.edovia.core");

    private final EdoviaClient client;
    private final Supplier<Heartbeat> source;
    private final Consumer<Throwable> onError;
    private final Consumer<ServerStatus> onSuccess;
    private final ScheduledExecutorService executor;
    private final AtomicInteger failures = new AtomicInteger();
    private volatile ServerStatus lastStatus;

    private HeartbeatTask(EdoviaClient client, Supplier<Heartbeat> source, Duration interval,
                          Consumer<Throwable> onError, Consumer<ServerStatus> onSuccess) {
        this.client = client;
        this.source = source;
        this.onError = onError;
        this.onSuccess = onSuccess;
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "edovia-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::beat, 0, interval.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void beat() {
        try {
            Heartbeat heartbeat = Objects.requireNonNull(source.get(), "The heartbeat supplier returned null");
            ServerStatus status = client.heartbeat(heartbeat);
            lastStatus = status;
            failures.set(0);
            if (onSuccess != null) {
                onSuccess.accept(status);
            }
        } catch (Throwable error) {
            failures.incrementAndGet();
            try {
                onError.accept(error);
            } catch (Throwable ignored) {
                // A broken error handler must not stop the heartbeats.
            }
        }
    }

    /**
     * Stops sending heartbeats. A heartbeat already in flight is allowed to finish. Safe to call
     * more than once.
     */
    public void stop() {
        executor.shutdown();
        client.forget(this);
    }

    /**
     * Returns whether the task is still running.
     *
     * @return {@code false} once {@link #stop()} was called
     */
    public boolean isRunning() {
        return !executor.isShutdown();
    }

    /**
     * Returns the status Edovia returned for the last successful heartbeat.
     *
     * @return the last status, or empty before the first success
     */
    public Optional<ServerStatus> lastStatus() {
        return Optional.ofNullable(lastStatus);
    }

    /**
     * Returns how many heartbeats in a row have failed.
     *
     * @return 0 after a success
     */
    public int consecutiveFailures() {
        return failures.get();
    }

    /**
     * Configures and starts a {@link HeartbeatTask}. Get one from {@link EdoviaClient#heartbeats()}.
     */
    public static final class Builder {

        private final EdoviaClient client;
        private Supplier<Heartbeat> source;
        private Duration interval = DEFAULT_INTERVAL;
        private Consumer<Throwable> onError = HeartbeatTask::logFailure;
        private Consumer<ServerStatus> onSuccess;

        Builder(EdoviaClient client) {
            this.client = client;
        }

        /**
         * Reports only the player count, read each time a heartbeat is sent.
         *
         * @param onlinePlayers returns the current player count
         * @return this builder
         */
        public Builder onlinePlayers(IntSupplier onlinePlayers) {
            Objects.requireNonNull(onlinePlayers, "onlinePlayers");
            this.source = () -> Heartbeat.of(onlinePlayers.getAsInt());
            return this;
        }

        /**
         * Reports a full heartbeat, built each time one is sent.
         *
         * @param heartbeat returns the heartbeat to send; must not return {@code null}
         * @return this builder
         */
        public Builder heartbeat(Supplier<Heartbeat> heartbeat) {
            this.source = Objects.requireNonNull(heartbeat, "heartbeat");
            return this;
        }

        /**
         * Sets how often to send a heartbeat. Edovia shows a server as offline after 5 minutes
         * without one, so anything from 30 to 60 seconds works well.
         *
         * @param interval at least {@link HeartbeatTask#MIN_INTERVAL}; defaults to {@link HeartbeatTask#DEFAULT_INTERVAL}
         * @return this builder
         * @throws IllegalArgumentException if the interval is shorter than the minimum
         */
        public Builder every(Duration interval) {
            Objects.requireNonNull(interval, "interval");
            if (interval.compareTo(MIN_INTERVAL) < 0) {
                throw new IllegalArgumentException("The heartbeat interval must be at least " + MIN_INTERVAL.toSeconds() + " seconds");
            }
            this.interval = interval;
            return this;
        }

        /**
         * Sets what to do when a heartbeat fails. By default the error is logged through
         * {@link System.Logger} as a warning. The task keeps running either way.
         *
         * @param onError receives the error, usually an {@link EdoviaException}
         * @return this builder
         */
        public Builder onError(Consumer<Throwable> onError) {
            this.onError = Objects.requireNonNull(onError, "onError");
            return this;
        }

        /**
         * Sets what to do after each successful heartbeat.
         *
         * @param onSuccess receives the status Edovia stored
         * @return this builder
         */
        public Builder onSuccess(Consumer<ServerStatus> onSuccess) {
            this.onSuccess = Objects.requireNonNull(onSuccess, "onSuccess");
            return this;
        }

        /**
         * Starts sending heartbeats: the first one right away, then one every interval.
         *
         * @return the running task
         * @throws IllegalStateException if neither {@link #onlinePlayers(IntSupplier)} nor
         *     {@link #heartbeat(Supplier)} was set, or the client has no server API key
         */
        public HeartbeatTask start() {
            if (source == null) {
                throw new IllegalStateException("Set onlinePlayers(...) or heartbeat(...) before start()");
            }
            client.requireKey();
            HeartbeatTask task = new HeartbeatTask(client, source, interval, onError, onSuccess);
            client.remember(task);
            return task;
        }
    }

    private static void logFailure(Throwable error) {
        LOGGER.log(System.Logger.Level.WARNING, "Edovia heartbeat failed: " + error.getMessage());
    }
}