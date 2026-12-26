package com.edovia.core;

import com.edovia.core.internal.Log;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The easiest way to connect a game server: start it once, then tell it about logins, logouts and
 * game ticks. It does the rest: the online status and player count, who is online, and handing out
 * store purchases, vote rewards and rewards from your team.
 *
 * <pre>{@code
 * // Once, after your server has finished loading:
 * EdoviaGame edovia = EdoviaGame.start(System.getenv("EDOVIA_SERVER_KEY"), (player, reward) -> {
 *     // Add reward.items() to the player's inventory here.
 *     return true;
 * });
 *
 * edovia.login(name);     // in your login code
 * edovia.logout(name);    // in your logout code
 * edovia.tick();          // in your game loop, every tick
 * edovia.close();         // when the server shuts down
 * }</pre>
 *
 * <p>Everything that talks to Edovia runs on background threads, so none of these hold up the game.
 * Only {@link #tick()} runs your code, because changing an inventory from another thread
 * while the game uses it can lose or duplicate items. With nothing to do, a tick costs next to nothing.
 *
 * <p>Votes, donations, the store and every other call are on {@link #client()}. Their async results also
 * arrive in {@link #tick()}.
 *
 * <p>The key needs the {@code status:write}, {@code players:write} and {@code deliveries:write} abilities.
 */
public final class EdoviaGame implements AutoCloseable {

    private static final Duration HEARTBEAT = Duration.ofSeconds(30);
    private static final long UPKEEP_SECONDS = 60;
    private static final long CLOSE_SECONDS = 3;

    private final EdoviaClient client;
    private final RewardHandler rewards;
    private final DeliveryPoller poller;
    /** Null when the client builder came with its own callback executor. */
    private final TickQueue ticks;
    /** Everyone online: lowercased name to the name as the game spells it. */
    private final Map<String, String> online = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<GiveResult>> checks = new ConcurrentHashMap<>();
    /** Reports logins and logouts one at a time, so they arrive in order. */
    private final ScheduledExecutorService reporter;
    /** Edovia's online list may be wrong: send all of it instead of single logins and logouts. */
    private volatile boolean outOfSync = true;
    private volatile boolean closed;
    private volatile Integer maxPlayers;
    private volatile String version;
    private volatile boolean maintenance;
    private int nextPlayer;

    private EdoviaGame(EdoviaClient client, TickQueue ticks, RewardHandler rewards) {
        this.client = client;
        this.ticks = ticks;
        this.rewards = rewards;
        this.reporter = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "edovia-players");
            thread.setDaemon(true);
            return thread;
        });
        client.heartbeats().heartbeat(this::heartbeat).every(HEARTBEAT).start();
        // The first run clears players left online by a crash.
        reporter.scheduleWithFixedDelay(this::upkeep, 0, UPKEEP_SECONDS, TimeUnit.SECONDS);
        this.poller = client.deliveries().poller().onlinePlayers(this::nextPlayers).handler(this::give).start();
    }

    /**
     * Connects your game server. Call it once, after the server has finished loading.
     *
     * @param serverKey the server API key ({@code edv_...}); read it from config or an environment variable
     * @param rewards gives a reward to a player in game
     * @return the running connection; keep it for {@link #login(String)}, {@link #logout(String)} and {@link #tick()}
     * @throws IllegalArgumentException if the key is missing or doesn't look like an Edovia key
     */
    public static EdoviaGame start(String serverKey, RewardHandler rewards) {
        return start(EdoviaClient.builder().serverKey(serverKey), rewards);
    }

    /**
     * Connects your game server with your own client settings, such as a timeout or a proxy.
     *
     * <p>If your base already has a way to run code on its game thread, set it as the
     * {@link EdoviaClient.Builder#callbackExecutor(Executor) callback executor}, and you don't need
     * {@link #tick()}.
     *
     * @param settings the client settings, with a server API key
     * @param rewards gives a reward to a player in game
     * @return the running connection
     * @throws IllegalStateException if the settings have no server API key
     */
    public static EdoviaGame start(EdoviaClient.Builder settings, RewardHandler rewards) {
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(rewards, "rewards");
        TickQueue ticks = settings.hasCallbackExecutor() ? null : new TickQueue();
        EdoviaClient client = settings.build(ticks);
        client.requireKey();
        return new EdoviaGame(client, ticks, rewards);
    }

    // ---------------------------------------------------------------- Called by the game

    /**
     * Tells Edovia a player logged in. Never waits, and never throws: a name Edovia can't take is logged and skipped.
     *
     * @param playerName the player's name
     */
    public void login(String playerName) {
        if (accepts(playerName)) {
            online.put(key(playerName), playerName);
            report(playerName, true);
        }
    }

    /**
     * Tells Edovia a player logged out. Never waits, and never throws.
     *
     * @param playerName the player's name
     */
    public void logout(String playerName) {
        if (accepts(playerName)) {
            online.remove(key(playerName));
            report(playerName, false);
        }
    }

    /**
     * Runs what has to happen on the game thread, such as giving rewards. Call it from your game loop, every tick.
     */
    public void tick() {
        if (ticks != null) {
            ticks.run();
        }
    }

    /**
     * Gives a player what's waiting for them right now, for a reward chest, an NPC or a command. It's optional:
     * everyone online gets their rewards within about 30 seconds anyway. Calling it again while a check
     * is still running joins that check. Use {@code thenAccept}, and don't wait for the result on the game thread:
     * the reward is given in the next {@link #tick()}.
     *
     * <pre>{@code
     * edovia.check(name).thenAccept(result -> {
     *     if (result.isEmpty()) {
     *         // tell the player nothing is waiting
     *     }
     * });
     * }</pre>
     *
     * @param playerName a player who is online
     * @return what was given, arriving on the game thread; fails with an {@link EdoviaException} if Edovia can't be
     *     reached
     * @throws IllegalArgumentException if the name is empty or longer than 64 characters
     */
    public CompletableFuture<GiveResult> check(String playerName) {
        Players.checkPlayer(null, playerName);
        String key = key(playerName);
        CompletableFuture<GiveResult> mine = new CompletableFuture<>();
        CompletableFuture<GiveResult> running = checks.putIfAbsent(key, mine);
        if (running != null) {
            return running;
        }
        client.deliveries().giveAsync(null, playerName, this::give).whenComplete((result, error) -> {
            checks.remove(key, mine);
            if (error != null) {
                mine.completeExceptionally(Deliveries.unwrap(error));
            } else {
                mine.complete(result);
            }
        });
        return mine;
    }

    // ---------------------------------------------------------------- Optional details

    /**
     * Sets how many players fit, shown next to the player count.
     *
     * @param maxPlayers the limit
     * @return this
     */
    public EdoviaGame maxPlayers(int maxPlayers) {
        Heartbeat.of(0).withMaxPlayers(maxPlayers);
        this.maxPlayers = maxPlayers;
        return this;
    }

    /**
     * Sets your server's version, shown on the dashboard.
     *
     * @param version such as {@code 1.4.2}
     * @return this
     */
    public EdoviaGame version(String version) {
        Heartbeat.of(0).withVersion(version);
        this.version = version;
        return this;
    }

    /**
     * Shows the server as under maintenance, or not. It can change at any time.
     *
     * @param maintenance whether the server is under maintenance
     * @return this
     */
    public EdoviaGame maintenance(boolean maintenance) {
        this.maintenance = maintenance;
        return this;
    }

    /**
     * Returns how many players are online.
     *
     * @return the count
     */
    public int onlineCount() {
        return online.size();
    }

    /**
     * The full client, for votes, donations, the store and everything else.
     *
     * @return the client
     */
    public EdoviaClient client() {
        return client;
    }

    /**
     * Disconnects when your server shuts down: logs everyone out in Edovia, and puts rewards that were about to be
     * given back in the queue. Waits at most 3 seconds. Safe to call more than once.
     */
    @Override
    public void close() {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
        }
        client.close();
        if (ticks != null) {
            ticks.close(); // from here give() puts everything back
        }
        online.clear();
        reporter.execute(this::syncPlayers);
        reporter.shutdown();
        try {
            reporter.awaitTermination(CLOSE_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---------------------------------------------------------------- Background work

    Heartbeat heartbeat() {
        Heartbeat heartbeat = Heartbeat.of(online.size()).withMaintenance(maintenance);
        if (maxPlayers != null) {
            heartbeat = heartbeat.withMaxPlayers(maxPlayers);
        }
        return version == null ? heartbeat : heartbeat.withVersion(version);
    }

    private DeliveryOutcome give(Delivery delivery) throws Exception {
        if (closed) {
            return DeliveryOutcome.retryLater("The game server was shutting down");
        }
        String name = delivery.playerName() == null ? null : online.get(key(delivery.playerName()));
        if (name == null) {
            return DeliveryOutcome.retryLater("Logged out");
        }
        return rewards.give(name, delivery)
                ? DeliveryOutcome.delivered()
                : DeliveryOutcome.retryLater("The player couldn't take it yet");
    }

    /** Who to collect rewards for: everyone online, or the next part of them when they don't fit in one claim. */
    private Collection<OnlinePlayer> nextPlayers() {
        List<String> names = new ArrayList<>(online.values());
        int count = Math.min(names.size(), Deliveries.MAX_PLAYERS);
        List<OnlinePlayer> players = new ArrayList<>(count);
        int first = count == names.size() ? 0 : nextPlayer % names.size();
        for (int i = 0; i < count; i++) {
            players.add(OnlinePlayer.named(names.get((first + i) % names.size())));
        }
        nextPlayer = first + count;
        return players;
    }

    private void report(String playerName, boolean login) {
        if (closed || outOfSync) {
            return; // the next sync sends everyone
        }
        try {
            reporter.execute(() -> {
                if (closed || outOfSync) {
                    return;
                }
                try {
                    if (login) {
                        client.players().login(null, playerName);
                    } else {
                        client.players().logout(null, playerName);
                    }
                } catch (RuntimeException error) {
                    outOfSync = true;
                    Log.warn("Edovia players: " + error.getMessage());
                }
            });
        } catch (RejectedExecutionException closing) {
            // close() logs everyone out.
        }
    }

    private void upkeep() {
        if (ticks != null && ticks.isStuck()) {
            Log.warn("Edovia is waiting for your game loop. Call tick() on EdoviaGame every game tick, or no rewards are given.");
        }
        if (outOfSync && !closed) {
            syncPlayers();
        }
    }

    private void syncPlayers() {
        // Before reading the list: whoever logs in from now on is reported separately, after this.
        outOfSync = false;
        try {
            List<OnlinePlayer> players = new ArrayList<>();
            for (String name : online.values()) {
                if (players.size() == Players.MAX_SYNC) {
                    break;
                }
                players.add(OnlinePlayer.named(name));
            }
            client.players().sync(players);
        } catch (RuntimeException error) {
            outOfSync = true;
            Log.warn("Edovia players: " + error.getMessage());
        }
    }

    private static boolean accepts(String playerName) {
        try {
            Players.checkPlayer(null, playerName);
            return true;
        } catch (IllegalArgumentException error) {
            Log.warn("Edovia skipped a player: " + error.getMessage());
            return false;
        }
    }

    /** Edovia matches names the same way. */
    private static String key(String playerName) {
        return playerName.trim().toLowerCase(Locale.ROOT);
    }

    /** Holds work for the game thread until the next tick. */
    private static final class TickQueue implements Executor {

        private static final long STUCK_NANOS = TimeUnit.SECONDS.toNanos(30);

        private final Queue<Runnable> work = new ConcurrentLinkedQueue<>();
        private volatile long lastRun = System.nanoTime();
        private volatile boolean closed;

        @Override
        public void execute(Runnable task) {
            if (!closed) {
                work.add(task);
                if (!closed || !work.remove(task)) {
                    return;
                }
            }
            throw new RejectedExecutionException("The game server is shutting down");
        }

        void run() {
            lastRun = System.nanoTime();
            Runnable task;
            while ((task = work.poll()) != null) {
                try {
                    task.run();
                } catch (Throwable error) {
                    Log.warn("Edovia task failed: " + error);
                }
            }
        }

        boolean isStuck() {
            return !work.isEmpty() && System.nanoTime() - lastRun > STUCK_NANOS;
        }

        void close() {
            closed = true;
            run();
        }
    }
}
