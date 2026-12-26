package com.edovia.core;

import com.edovia.core.internal.Compat;
import com.edovia.core.internal.Transport;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.IntSupplier;
import java.util.regex.Pattern;

/**
 * The Edovia API client. Create one per server and reuse it: it is thread-safe.
 *
 * <h2>Quick start</h2>
 *
 * <pre>{@code
 * // The key comes from the server's "API keys" page. Keep it in config or an environment
 * // variable, and never ship it to players.
 * EdoviaClient edovia = EdoviaClient.create(System.getenv("EDOVIA_SERVER_KEY"));
 *
 * // Report status every 60 seconds on a background thread:
 * edovia.startHeartbeats(() -> world.getPlayers().size());
 *
 * // Players and rewards:
 * edovia.players().loginAsync(player.getId(), player.getName());
 * edovia.deliveries().claimAsync(player.getId(), player.getName());
 *
 * // On shutdown:
 * edovia.close();
 * }</pre>
 *
 * <p>For a game server, {@link EdoviaGame} does all of this for you.
 *
 * <h2>Blocking and async calls</h2>
 *
 * Every call has a blocking form, such as {@link #heartbeat(int)}, and an async form that returns a
 * {@link CompletableFuture}, such as {@link #heartbeatAsync(int)}. Use the async form, or
 * {@link #startHeartbeats(IntSupplier)}, from a game thread so it never waits on the network.
 *
 * <p>Async results arrive on an HTTP thread. To have them arrive on your game thread instead, set
 * {@link Builder#callbackExecutor(Executor)} to however your base runs code there, for example
 * {@code .callbackExecutor(World::submit)}. Blocking calls never use it, so they are safe to make
 * from any thread.
 *
 * <h2>Errors and retries</h2>
 *
 * Network errors, timeouts, HTTP 5xx and short rate limits are retried with backoff (2 retries by
 * default). Anything else fails straight away. Failures are thrown as {@link EdoviaException}:
 * {@link EdoviaAuthException} for a bad key, {@link EdoviaRateLimitException} for too many requests,
 * and {@link EdoviaApiException} for other API errors. In async calls the future completes with
 * the same exception.
 */
public final class EdoviaClient implements AutoCloseable {

    /** The Edovia site the client talks to unless {@link Builder#baseUrl(String)} says otherwise. */
    public static final String DEFAULT_BASE_URL = "https://edovia.app";

    /** Every server API key starts with this. */
    public static final String KEY_PREFIX = "edv_";

    private static final Pattern PUBLIC_ID = Pattern.compile("[0-9A-Za-z]{26}");
    private static final String VERSION = loadVersion();

    private final Transport transport;
    private final Executor callbackExecutor;
    private final List<HeartbeatTask> tasks = new CopyOnWriteArrayList<>();
    private final List<DeliveryPoller> pollers = new CopyOnWriteArrayList<>();
    private final Players players = new Players(this);
    private final Deliveries deliveries = new Deliveries(this);
    private final Votes votes = new Votes(this);
    private final Purchases purchases = new Purchases(this);
    private final Store store = new Store(this);
    private final Launcher launcher = new Launcher(this);

    private EdoviaClient(Transport transport, Executor callbackExecutor) {
        this.transport = transport;
        this.callbackExecutor = callbackExecutor;
    }

    /**
     * Creates a client with a server API key and default settings.
     *
     * @param serverKey the server API key ({@code edv_...})
     * @return the client
     * @throws IllegalArgumentException if the key is missing or doesn't look like an Edovia key
     */
    public static EdoviaClient create(String serverKey) {
        return builder().serverKey(serverKey).build();
    }

    /**
     * Creates a client without a key, for public calls such as {@link #publicServer(String)}. This
     * is what a launcher or website should use.
     *
     * @return the client
     */
    public static EdoviaClient createPublic() {
        return builder().build();
    }

    /**
     * Starts building a client with custom settings.
     *
     * <pre>{@code
     * EdoviaClient edovia = EdoviaClient.builder()
     *         .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
     *         .timeout(Duration.ofSeconds(5))
     *         .build();
     * }</pre>
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns this library's version, such as {@code 0.1.0}.
     *
     * @return the version
     */
    public static String version() {
        return VERSION;
    }

    // ---------------------------------------------------------------- Status

    /**
     * Reports the player count. Shortcut for {@code heartbeat(Heartbeat.of(onlinePlayers))}.
     *
     * @param onlinePlayers players online
     * @return the status Edovia stored
     * @throws EdoviaException if the call failed
     * @throws IllegalStateException if this client has no server API key
     * @see #heartbeat(Heartbeat)
     */
    public ServerStatus heartbeat(int onlinePlayers) {
        return heartbeat(Heartbeat.of(onlinePlayers));
    }

    /**
     * Reports that the server is online, with its player count and anything else in the heartbeat.
     * Send one every 30 to 60 seconds; Edovia shows the server as offline after 5 minutes without one.
     * {@link #startHeartbeats(IntSupplier)} does this for you. Needs the {@code status:write} ability.
     *
     * @param heartbeat what to report
     * @return the status Edovia stored
     * @throws EdoviaException if the call failed
     * @throws IllegalStateException if this client has no server API key
     */
    public ServerStatus heartbeat(Heartbeat heartbeat) {
        return await(heartbeatAsync(heartbeat));
    }

    /**
     * Async form of {@link #heartbeat(int)}.
     *
     * @param onlinePlayers players online
     * @return a future with the status Edovia stored
     */
    public CompletableFuture<ServerStatus> heartbeatAsync(int onlinePlayers) {
        return heartbeatAsync(Heartbeat.of(onlinePlayers));
    }

    /**
     * Async form of {@link #heartbeat(Heartbeat)}.
     *
     * @param heartbeat what to report
     * @return a future with the status Edovia stored
     * @throws IllegalStateException if this client has no server API key
     */
    public CompletableFuture<ServerStatus> heartbeatAsync(Heartbeat heartbeat) {
        Objects.requireNonNull(heartbeat, "heartbeat");
        requireKey();
        return callback(transport.request("POST", "/server/heartbeat", heartbeat.toJson(), true)
                .thenApply(data -> toStatus(asMap(data))));
    }

    /**
     * Starts sending heartbeats every 60 seconds on a background thread, reading the player count
     * each time. Failures are logged as warnings and the task keeps going.
     *
     * <pre>{@code
     * edovia.startHeartbeats(() -> world.getPlayers().size());
     * }</pre>
     *
     * <p>Use {@link #heartbeats()} to change the interval, send more than the player count, or
     * handle errors yourself.
     *
     * @param onlinePlayers returns the current player count
     * @return the running task; {@link #close()} also stops it
     * @throws IllegalStateException if this client has no server API key
     */
    public HeartbeatTask startHeartbeats(IntSupplier onlinePlayers) {
        return heartbeats().onlinePlayers(onlinePlayers).start();
    }

    /**
     * Configures automatic heartbeats. Finish with {@link HeartbeatTask.Builder#start()}.
     *
     * @return a heartbeat task builder
     */
    public HeartbeatTask.Builder heartbeats() {
        return new HeartbeatTask.Builder(this);
    }

    // ---------------------------------------------------------------- Servers

    /**
     * Returns the server this client's key belongs to, with its live status. Needs the
     * {@code server:read} ability.
     *
     * @return the server
     * @throws EdoviaException if the call failed
     * @throws IllegalStateException if this client has no server API key
     */
    public Server server() {
        return await(serverAsync());
    }

    /**
     * Async form of {@link #server()}.
     *
     * @return a future with the server
     * @throws IllegalStateException if this client has no server API key
     */
    public CompletableFuture<Server> serverAsync() {
        requireKey();
        return callback(transport.request("GET", "/server", null, true)
                .thenApply(data -> toServer(asMap(data))));
    }

    /**
     * Returns any server's public info by its public ID. Needs no key, so it is safe in a launcher.
     *
     * @param publicId the server's public ID (a ULID), shown on its API keys page
     * @return the server
     * @throws EdoviaApiException with {@link EdoviaApiException#NOT_FOUND} if there is no such server
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the ID isn't a ULID
     */
    public Server publicServer(String publicId) {
        return await(publicServerAsync(publicId));
    }

    /**
     * Async form of {@link #publicServer(String)}.
     *
     * @param publicId the server's public ID (a ULID)
     * @return a future with the server
     * @throws IllegalArgumentException if the ID isn't a ULID
     */
    public CompletableFuture<Server> publicServerAsync(String publicId) {
        if (publicId == null || !PUBLIC_ID.matcher(publicId).matches()) {
            throw new IllegalArgumentException("A public server ID is a 26-character ULID");
        }
        return callback(transport.request("GET", "/servers/" + publicId.toLowerCase(), null, false)
                .thenApply(data -> toServer(asMap(data))));
    }

    // ---------------------------------------------------------------- Players and deliveries

    /**
     * Reports logins, logouts and who is online. Needs the {@code players:write} ability.
     *
     * @return the players client
     */
    public Players players() {
        return players;
    }

    /**
     * Claims and confirms rewards to give players in game. Needs the {@code deliveries:write} ability.
     *
     * @return the deliveries client
     */
    public Deliveries deliveries() {
        return deliveries;
    }

    /**
     * Reads where players can vote and the top voters. Needs the {@code votes:read} ability.
     *
     * @return the votes client
     */
    public Votes votes() {
        return votes;
    }

    /**
     * Reads what players spent in the store and the top donors. Needs the {@code purchases:read}
     * ability.
     *
     * @return the purchases client
     */
    public Purchases purchases() {
        return purchases;
    }

    /**
     * Reads the store catalog, with sale prices and links to each item on the website store, to
     * show the store in game. Any key of the server works.
     *
     * @return the store client
     */
    public Store store() {
        return store;
    }

    /**
     * The calls a launcher makes: server info, look, clients and signed manifests. They need no key.
     *
     * @return the launcher client
     */
    public Launcher launcher() {
        return launcher;
    }

    // ---------------------------------------------------------------- Lifecycle

    /**
     * Returns whether this client has a server API key, which non-public calls need.
     *
     * @return {@code true} if a key is set
     */
    public boolean hasServerKey() {
        return transport.hasApiKey();
    }

    /**
     * Stops every heartbeat task and delivery poller this client started. The client can still make
     * calls afterwards.
     */
    @Override
    public void close() {
        for (HeartbeatTask task : tasks) {
            task.stop();
        }
        tasks.clear();
        for (DeliveryPoller poller : pollers) {
            poller.stop();
        }
        pollers.clear();
    }

    @Override
    public String toString() {
        // Never include the key.
        return "EdoviaClient{version=" + VERSION + ", serverKey=" + (hasServerKey() ? "set" : "none") + "}";
    }

    void requireKey() {
        if (!transport.hasApiKey()) {
            throw new IllegalStateException("This call needs a server API key. Create the client with EdoviaClient.create(key).");
        }
    }

    void remember(HeartbeatTask task) {
        tasks.add(task);
    }

    void forget(HeartbeatTask task) {
        tasks.remove(task);
    }

    void remember(DeliveryPoller poller) {
        pollers.add(poller);
    }

    void forget(DeliveryPoller poller) {
        pollers.remove(poller);
    }

    Executor callbackExecutor() {
        return callbackExecutor;
    }

    /**
     * Makes an async result complete on the {@link Builder#callbackExecutor(Executor) callback
     * executor}, when one is set. {@link #await(CompletableFuture)} waits on the original instead,
     * so a blocking call on the game thread can't wait on itself.
     */
    <T> CompletableFuture<T> callback(CompletableFuture<T> source) {
        if (callbackExecutor == null || source instanceof CallbackFuture) {
            return source;
        }
        CallbackFuture<T> result = new CallbackFuture<>(source);
        source.whenComplete((value, error) -> {
            try {
                callbackExecutor.execute(() -> {
                    if (error != null) {
                        result.completeExceptionally(error);
                    } else {
                        result.complete(value);
                    }
                });
            } catch (RuntimeException rejected) {
                // The game's executor refused (for example, it's shutting down): complete here instead.
                if (error != null) {
                    result.completeExceptionally(error);
                } else {
                    result.complete(value);
                }
            }
        });
        return result;
    }

    /** A future that completes on the callback executor, remembering the one it follows. */
    private static final class CallbackFuture<T> extends CompletableFuture<T> {
        private final CompletableFuture<T> source;

        CallbackFuture(CompletableFuture<T> source) {
            this.source = source;
        }
    }

    Transport transport() {
        return transport;
    }

    static <T> T await(CompletableFuture<T> future) {
        if (future instanceof CallbackFuture) {
            future = ((CallbackFuture<T>) future).source;
        }
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new EdoviaException("Interrupted while waiting for Edovia", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            if (cause instanceof EdoviaException) {
                // Rethrow the same type, so callers can catch EdoviaAuthException etc.
                throw (EdoviaException) cause;
            }
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new EdoviaException("Edovia call failed: " + cause, cause);
        }
    }

    // ---------------------------------------------------------------- Mapping

    static Map<?, ?> asMap(Object data) {
        if (!(data instanceof Map)) {
            throw new EdoviaException("Edovia sent an unexpected response");
        }
        return (Map<?, ?>) data;
    }

    static Server toServer(Map<?, ?> data) {
        Object status = data.get("status");
        return new Server(
                string(data, "id"),
                string(data, "name"),
                string(data, "slug"),
                string(data, "description"),
                string(data, "game"),
                string(data, "website_url"),
                status instanceof Map ? toStatus((Map<?, ?>) status) : null);
    }

    static ServerStatus toStatus(Map<?, ?> data) {
        Integer maxPlayers = integer(data, "max_players");
        Integer onlinePlayers = integer(data, "online_players");
        return new ServerStatus(
                Boolean.TRUE.equals(data.get("online")),
                onlinePlayers == null ? 0 : onlinePlayers,
                maxPlayers,
                string(data, "version"),
                Boolean.TRUE.equals(data.get("maintenance")),
                instant(data, "last_heartbeat_at"),
                toPending(data.get("pending_deliveries")));
    }

    static PendingDeliveries toPending(Object value) {
        if (!(value instanceof Map)) {
            return null;
        }
        Map<?, ?> data = (Map<?, ?>) value;
        Map<String, Integer> bySource = new LinkedHashMap<>();
        if (data.get("by_source") instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) data.get("by_source")).entrySet()) {
                if (entry.getValue() instanceof Number) {
                    bySource.put(String.valueOf(entry.getKey()), ((Number) entry.getValue()).intValue());
                }
            }
        }
        return new PendingDeliveries(intOr(data, "total", 0), intOr(data, "players", 0), bySource);
    }

    static String string(Map<?, ?> data, String key) {
        Object value = data.get(key);
        return value == null ? null : String.valueOf(value);
    }

    static int intOr(Map<?, ?> data, String key, int fallback) {
        Integer value = integer(data, key);
        return value == null ? fallback : value;
    }

    static Integer integer(Map<?, ?> data, String key) {
        Object value = data.get(key);
        return value instanceof Number ? ((Number) value).intValue() : null;
    }

    static Instant instant(Map<?, ?> data, String key) {
        Object value = data.get(key);
        if (!(value instanceof String)) {
            return null;
        }
        try {
            return OffsetDateTime.parse((String) value).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String loadVersion() {
        try (InputStream in = EdoviaClient.class.getResourceAsStream("version.properties")) {
            if (in != null) {
                Properties properties = new Properties();
                properties.load(in);
                return properties.getProperty("version", "dev");
            }
        } catch (IOException ignored) {
            // Fall through.
        }
        return "dev";
    }

    /**
     * Builds an {@link EdoviaClient}. Get one from {@link EdoviaClient#builder()}.
     */
    public static final class Builder {

        private String serverKey;
        private String baseUrl = DEFAULT_BASE_URL;
        private Duration timeout = Duration.ofSeconds(10);
        private int maxRetries = 2;
        private Duration retryBackoff = Duration.ofMillis(500);
        private Duration maxRetryAfter = Duration.ofSeconds(30);
        private ConnectionFactory connectionFactory;
        private Executor callbackExecutor;

        private Builder() {
        }

        /**
         * Sets the server API key, from the server's <b>API keys</b> page. Leave it out for a
         * public-only client.
         *
         * @param serverKey the key ({@code edv_...}); read it from config or an environment variable
         * @return this builder
         * @throws IllegalArgumentException if the key doesn't look like an Edovia key
         */
        public Builder serverKey(String serverKey) {
            if (serverKey == null || Compat.isBlank(serverKey)) {
                throw new IllegalArgumentException("The server API key is empty. Set it from your config or the EDOVIA_SERVER_KEY environment variable.");
            }
            String trimmed = serverKey.trim();
            if (!trimmed.startsWith(KEY_PREFIX)) {
                // Don't echo the value: it might be some other secret.
                throw new IllegalArgumentException("That doesn't look like an Edovia server API key (they start with " + KEY_PREFIX + ")");
            }
            if (!trimmed.chars().allMatch(c -> c > 0x20 && c < 0x7F)) {
                throw new IllegalArgumentException("The server API key has a space, line break or other stray character in it. Copy it again.");
            }
            this.serverKey = trimmed;
            return this;
        }

        /**
         * Sets the Edovia site to talk to. Only needed for local development or a self-hosted
         * Edovia, for example {@code http://edovia.localhost:8000}.
         *
         * @param baseUrl the site root; {@code /api/v1} is added for you
         * @return this builder
         */
        public Builder baseUrl(String baseUrl) {
            Objects.requireNonNull(baseUrl, "baseUrl");
            if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
                throw new IllegalArgumentException("baseUrl must start with http:// or https://");
            }
            this.baseUrl = baseUrl;
            return this;
        }

        /**
         * Sets the timeout of a single request attempt. Default 10 seconds.
         *
         * @param timeout a positive duration
         * @return this builder
         */
        public Builder timeout(Duration timeout) {
            Objects.requireNonNull(timeout, "timeout");
            if (timeout.isNegative() || timeout.isZero()) {
                throw new IllegalArgumentException("timeout must be positive");
            }
            this.timeout = timeout;
            return this;
        }

        /**
         * Sets how many times a transient failure is retried. Default 2; 0 turns retries off, except
         * that Java itself sends a request again when the connection closes before any reply. Every
         * call is safe to repeat.
         *
         * @param maxRetries from 0 to 10
         * @return this builder
         */
        public Builder maxRetries(int maxRetries) {
            if (maxRetries < 0 || maxRetries > 10) {
                throw new IllegalArgumentException("maxRetries must be between 0 and 10");
            }
            this.maxRetries = maxRetries;
            return this;
        }

        /**
         * Opens connections your own way, for example through a proxy or with your own TLS settings.
         *
         * @param connectionFactory opens each connection
         * @return this builder
         */
        public Builder connectionFactory(ConnectionFactory connectionFactory) {
            this.connectionFactory = Objects.requireNonNull(connectionFactory, "connectionFactory");
            return this;
        }

        /**
         * Runs async results on your own executor, usually your game thread, so code in
         * {@code thenAccept} can touch the game world directly. Delivery pollers hand out
         * deliveries on it too. By default results arrive on an HTTP thread.
         *
         * <pre>{@code
         * EdoviaClient edovia = EdoviaClient.builder()
         *         .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
         *         .callbackExecutor(task -> World.submit(task))
         *         .build();
         * }</pre>
         *
         * <p>Blocking calls ignore it, so they never wait on the thread they run on.
         *
         * @param callbackExecutor runs each result; must not block for long
         * @return this builder
         */
        public Builder callbackExecutor(Executor callbackExecutor) {
            this.callbackExecutor = Objects.requireNonNull(callbackExecutor, "callbackExecutor");
            return this;
        }

        Builder retryBackoff(Duration retryBackoff) {
            this.retryBackoff = retryBackoff;
            return this;
        }

        Builder maxRetryAfter(Duration maxRetryAfter) {
            this.maxRetryAfter = maxRetryAfter;
            return this;
        }

        /**
         * Builds the client.
         *
         * @return the client
         */
        public EdoviaClient build() {
            return build(null);
        }

        boolean hasCallbackExecutor() {
            return callbackExecutor != null;
        }

        /** Builds with this callback executor when none was set. */
        EdoviaClient build(Executor fallbackExecutor) {
            String root = baseUrl.replaceAll("/+$", "");
            if (!root.endsWith("/api/v1")) {
                root = root + "/api/v1";
            }
            String userAgent = "edovia-java-core/" + VERSION + " (Java " + Compat.javaVersion() + ")";
            return new EdoviaClient(new Transport(connectionFactory, root, serverKey, timeout, maxRetries,
                    retryBackoff, maxRetryAfter, userAgent), callbackExecutor != null ? callbackExecutor : fallbackExecutor);
        }
    }
}
