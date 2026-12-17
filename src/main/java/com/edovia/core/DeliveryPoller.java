package com.edovia.core;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Hands out rewards on a background thread: every interval it claims what's waiting for the
 * players online, gives each delivery to your {@link DeliveryHandler}, and confirms or returns it.
 * Rewards sent from the dashboard, vote rewards and store purchases all arrive this way.
 *
 * <pre>{@code
 * EdoviaClient edovia = EdoviaClient.builder()
 *         .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
 *         .callbackExecutor(task -> World.submit(task))   // the handler runs on the game thread
 *         .build();
 *
 * DeliveryPoller poller = edovia.deliveries().poller()
 *         .onlinePlayers(() -> World.getPlayers().stream()
 *                 .map(p -> OnlinePlayer.of(p.getId(), p.getName()))
 *                 .toList())
 *         .handler(delivery -> {
 *             Player player = World.findPlayer(delivery.playerName());
 *             if (player == null) {
 *                 return DeliveryOutcome.retryLater("Logged out");
 *             }
 *             delivery.items().forEach(item -> player.getInventory().add(item.idAsInt(), item.amount()));
 *             return DeliveryOutcome.delivered();
 *         })
 *         .remember(GivenDeliveries.file(Path.of("data", "edovia-given.txt")))
 *         .start();
 *
 * // When a player types ::claim, check now instead of waiting:
 * poller.pollNow();
 * }</pre>
 *
 * <p>Nothing is given twice: the poller remembers each delivery it gave until Edovia confirms it,
 * so if a confirm doesn't get through and the delivery comes back, it is only confirmed. Use
 * {@link GivenDeliveries#file(java.nio.file.Path)} to keep that memory across restarts.
 *
 * <p>The poller's thread is a daemon thread. Errors go to {@link Builder#onError(Consumer)} and
 * the poller keeps going. {@link EdoviaClient#close()} stops it.
 */
public final class DeliveryPoller {

    /** How often to poll unless you choose otherwise. */
    public static final Duration DEFAULT_INTERVAL = Duration.ofSeconds(30);

    /** The shortest interval allowed, to stay well inside the API's rate limit. */
    public static final Duration MIN_INTERVAL = Duration.ofSeconds(10);

    private static final System.Logger LOGGER = System.getLogger("com.edovia.core");

    /** Claims in a row when each one comes back full, before waiting for the next interval. */
    private static final int MAX_ROUNDS = 5;

    private final EdoviaClient client;
    private final Supplier<? extends Collection<OnlinePlayer>> onlinePlayers;
    private final DeliveryHandler handler;
    private final GivenDeliveries given;
    private final Consumer<Throwable> onError;
    private final ScheduledExecutorService executor;
    private final AtomicInteger failures = new AtomicInteger();
    private final AtomicLong delivered = new AtomicLong();

    private DeliveryPoller(Builder builder) {
        this.client = builder.client;
        this.onlinePlayers = builder.onlinePlayers;
        this.handler = builder.handler;
        this.given = builder.given;
        this.onError = builder.onError;
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "edovia-deliveries");
            thread.setDaemon(true);
            return thread;
        });
        long interval = builder.interval.toMillis();
        executor.scheduleWithFixedDelay(this::poll, builder.initialDelay.toMillis(), interval, TimeUnit.MILLISECONDS);
    }

    /**
     * Polls right away, for example when a player types {@code ::claim}, without waiting for the
     * next interval. Polls never overlap: if one is running, this one runs after it.
     */
    public void pollNow() {
        if (isRunning()) {
            try {
                executor.execute(this::poll);
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // Stopped in the meantime.
            }
        }
    }

    /**
     * Stops polling. A poll already running is allowed to finish. Safe to call more than once.
     */
    public void stop() {
        executor.shutdown();
        client.forget(this);
    }

    /**
     * Returns whether the poller is still running.
     *
     * @return {@code false} once {@link #stop()} was called
     */
    public boolean isRunning() {
        return !executor.isShutdown();
    }

    /**
     * Returns how many polls in a row have failed.
     *
     * @return 0 after a successful poll
     */
    public int consecutiveFailures() {
        return failures.get();
    }

    /**
     * Returns how many deliveries this poller has given since it started.
     *
     * @return the count
     */
    public long deliveredCount() {
        return delivered.get();
    }

    private void poll() {
        try {
            for (int round = 0; round < MAX_ROUNDS && isRunning(); round++) {
                List<Delivery> claimed = claim();
                for (Delivery delivery : claimed) {
                    process(delivery);
                }
                if (claimed.size() < Deliveries.MAX_CLAIM) {
                    break;
                }
            }
            failures.set(0);
        } catch (Throwable error) {
            failures.incrementAndGet();
            report(error);
        }
    }

    private List<Delivery> claim() throws Exception {
        if (onlinePlayers == null) {
            return client.deliveries().claimAny(Deliveries.MAX_CLAIM);
        }
        Collection<OnlinePlayer> online = onGameThread(onlinePlayers::get);
        if (online == null || online.isEmpty()) {
            return List.of();
        }
        return client.deliveries().claimFor(online);
    }

    private void process(Delivery delivery) {
        try {
            if (!given.contains(delivery.id())) {
                DeliveryOutcome outcome;
                try {
                    outcome = Objects.requireNonNull(onGameThread(() -> handler.handle(delivery)),
                            "The delivery handler returned null");
                } catch (Throwable error) {
                    // It may have given part of it: never hand it out again by itself.
                    report(error);
                    client.deliveries().fail(delivery.id(), "Error in the game's delivery handler: " + error, false);
                    return;
                }
                switch (outcome.type()) {
                    case RETRY_LATER:
                        client.deliveries().fail(delivery.id(), outcome.reason(), true);
                        return;
                    case FAILED:
                        client.deliveries().fail(delivery.id(), outcome.reason(), false);
                        return;
                    default:
                        given.add(delivery.id());
                        delivered.incrementAndGet();
                }
            }
            client.deliveries().confirm(delivery.id());
            given.remove(delivery.id());
        } catch (Throwable error) {
            // A failed confirm: the ID stays remembered, so the delivery is only confirmed when it comes back.
            report(error);
        }
    }

    /** Runs on the callback executor when there is one, and waits for the result. */
    private <T> T onGameThread(ThrowingSupplier<T> work) throws Exception {
        Executor executor = client.callbackExecutor();
        if (executor == null) {
            return work.get();
        }
        CompletableFuture<T> result = new CompletableFuture<>();
        executor.execute(() -> {
            try {
                result.complete(work.get());
            } catch (Throwable error) {
                result.completeExceptionally(error);
            }
        });
        try {
            return result.get();
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw (Error) cause;
        }
    }

    private void report(Throwable error) {
        try {
            onError.accept(error);
        } catch (Throwable ignored) {
            // A broken error handler must not stop the poller.
        }
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    /**
     * Configures and starts a {@link DeliveryPoller}. Get one from {@link Deliveries#poller()}.
     */
    public static final class Builder {

        private final EdoviaClient client;
        private Supplier<? extends Collection<OnlinePlayer>> onlinePlayers;
        private boolean anyPlayer;
        private DeliveryHandler handler;
        private GivenDeliveries given;
        private Duration interval = DEFAULT_INTERVAL;
        private Duration initialDelay = Duration.ofSeconds(5);
        private Consumer<Throwable> onError = Builder::logFailure;

        Builder(EdoviaClient client) {
            this.client = client;
        }

        /**
         * Claims only for the players online, read at each poll. This is what most servers want.
         * It runs on the callback executor when one is set.
         *
         * @param onlinePlayers returns everyone online now, at most {@value Deliveries#MAX_PLAYERS}
         * @return this builder
         */
        public Builder onlinePlayers(Supplier<? extends Collection<OnlinePlayer>> onlinePlayers) {
            this.onlinePlayers = Objects.requireNonNull(onlinePlayers, "onlinePlayers");
            this.anyPlayer = false;
            return this;
        }

        /**
         * Claims for anyone, online or not, for games that can deliver to offline players, such as
         * through a mailbox or the database.
         *
         * @return this builder
         */
        public Builder anyPlayer() {
            this.onlinePlayers = null;
            this.anyPlayer = true;
            return this;
        }

        /**
         * Sets what gives each delivery in game.
         *
         * @param handler gives a delivery and says what happened
         * @return this builder
         */
        public Builder handler(DeliveryHandler handler) {
            this.handler = Objects.requireNonNull(handler, "handler");
            return this;
        }

        /**
         * Sets where to remember deliveries that were given but not yet confirmed. Defaults to
         * {@link GivenDeliveries#inMemory()}. Use {@link GivenDeliveries#file(java.nio.file.Path)} to survive
         * restarts.
         *
         * @param given the store
         * @return this builder
         */
        public Builder remember(GivenDeliveries given) {
            this.given = Objects.requireNonNull(given, "given");
            return this;
        }

        /**
         * Sets how often to poll. Default 30 seconds.
         *
         * @param interval at least {@link DeliveryPoller#MIN_INTERVAL}
         * @return this builder
         * @throws IllegalArgumentException if the interval is shorter than the minimum
         */
        public Builder every(Duration interval) {
            Objects.requireNonNull(interval, "interval");
            if (interval.compareTo(MIN_INTERVAL) < 0) {
                throw new IllegalArgumentException("The poll interval must be at least " + MIN_INTERVAL.toSeconds() + " seconds");
            }
            this.interval = interval;
            return this;
        }

        /**
         * Sets how long to wait before the first poll, so the server can finish starting. Default
         * 5 seconds.
         *
         * @param initialDelay zero or more
         * @return this builder
         */
        public Builder initialDelay(Duration initialDelay) {
            Objects.requireNonNull(initialDelay, "initialDelay");
            if (initialDelay.isNegative()) {
                throw new IllegalArgumentException("initialDelay can't be negative");
            }
            this.initialDelay = initialDelay;
            return this;
        }

        /**
         * Sets what to do when a poll, a handler or a confirm fails. By default the error is
         * logged through {@link System.Logger} as a warning. The poller keeps going either way.
         *
         * @param onError receives the error
         * @return this builder
         */
        public Builder onError(Consumer<Throwable> onError) {
            this.onError = Objects.requireNonNull(onError, "onError");
            return this;
        }

        /**
         * Starts polling.
         *
         * @return the running poller
         * @throws IllegalStateException if no handler was set, neither
         *     {@link #onlinePlayers(Supplier)} nor {@link #anyPlayer()} was chosen, or the client has
         *     no server API key
         */
        public DeliveryPoller start() {
            if (handler == null) {
                throw new IllegalStateException("Set handler(...) before start()");
            }
            if (onlinePlayers == null && !anyPlayer) {
                throw new IllegalStateException("Choose onlinePlayers(...) or anyPlayer() before start()");
            }
            client.requireKey();
            if (given == null) {
                given = GivenDeliveries.inMemory();
            }
            DeliveryPoller poller = new DeliveryPoller(this);
            client.remember(poller);
            return poller;
        }

        private static void logFailure(Throwable error) {
            LOGGER.log(System.Logger.Level.WARNING, "Edovia deliveries: " + error.getMessage());
        }
    }
}
