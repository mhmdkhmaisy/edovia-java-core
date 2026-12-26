package com.edovia.core;

import com.edovia.core.internal.Compat;
import com.edovia.core.internal.Log;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.regex.Pattern;

/**
 * Hands out rewards waiting in Edovia: rewards your team sends from the dashboard, vote rewards
 * and store purchases. Get it from {@link EdoviaClient#deliveries()}. Every call needs the
 * {@code deliveries:write} ability.
 *
 * <p>You write one thing: the code that gives the items, a {@link DeliveryHandler}. Then either let
 * a {@link #poller() DeliveryPoller} hand out rewards to everyone online on a timer, or check one
 * player when you like, such as when they log in or open a reward chest:
 *
 * <pre>{@code
 * edovia.deliveries().giveAsync(player.getId(), player.getName(), delivery -> {
 *     if (player.getInventory().freeSlots() < delivery.items().size()) {
 *         return DeliveryOutcome.retryLater("Inventory full");
 *     }
 *     delivery.items().forEach(item -> player.getInventory().add(item.idAsInt(), item.amount()));
 *     return DeliveryOutcome.delivered();
 * });
 * }</pre>
 *
 * <p><b>Nothing is given twice, and you don't have to remember anything.</b> Right before your
 * handler runs, Edovia marks the deliveries as being given. From then on it never hands them out
 * again by itself, even if your server crashes or the network drops. If the server stops before
 * it could report what happened, your team sees the delivery as "Needs checking" on the
 * Rewards page and decides whether to send it again.
 *
 * <p>{@link #claim(String, String) claim}, {@link #confirm(String) confirm} and
 * {@link #fail(String, String, boolean) fail} are the separate steps, for games that need full
 * control. A claim lasts 10 minutes, and a delivery that isn't confirmed or failed by then goes
 * back to the queue. With these, remembering what you already gave is up to you.
 *
 * <p>Each claim sends a fresh {@code Idempotency-Key}, so when a claim is retried after a lost
 * response, Edovia returns the deliveries the first attempt claimed instead of holding them for
 * 10 minutes.
 */
public final class Deliveries {

    /** The most deliveries one claim returns. */
    public static final int MAX_CLAIM = 100;

    /** The most players one {@link #claimFor(Collection)} takes. */
    public static final int MAX_PLAYERS = 1000;

    private static final Pattern DELIVERY_ID = Pattern.compile("[0-9A-Za-z]{26}");

    private final EdoviaClient client;

    Deliveries(EdoviaClient client) {
        this.client = client;
    }

    /**
     * Claims everything waiting for one player: deliveries for their ID and deliveries addressed
     * to their name, such as vote rewards.
     *
     * @param id your game's ID for the player, or {@code null} to claim by name only
     * @param name the player's name
     * @return the claimed deliveries, oldest first; empty if there are none
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the ID or name breaks the API's limits
     */
    public List<Delivery> claim(String id, String name) {
        return EdoviaClient.await(claimAsync(id, name));
    }

    /**
     * Claims everything waiting for a player with a numeric ID.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return the claimed deliveries, oldest first; empty if there are none
     * @throws EdoviaException if the call failed
     */
    public List<Delivery> claim(long id, String name) {
        return claim(Long.toString(id), name);
    }

    /**
     * Async form of {@link #claim(String, String)}.
     *
     * @param id your game's ID for the player, or {@code null}
     * @param name the player's name
     * @return a future with the claimed deliveries
     */
    public CompletableFuture<List<Delivery>> claimAsync(String id, String name) {
        Players.checkPlayer(id, name);
        client.requireKey();
        return client.callback(claimRequest("/deliveries/claim", Collections.singletonMap("player", Players.body(id, name))));
    }

    /**
     * Async form of {@link #claim(long, String)}.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return a future with the claimed deliveries
     */
    public CompletableFuture<List<Delivery>> claimAsync(long id, String name) {
        return claimAsync(Long.toString(id), name);
    }

    /**
     * Claims waiting deliveries for any player, for games that deliver to offline players, such as
     * through a mailbox.
     *
     * @param limit how many to claim, from 1 to {@value #MAX_CLAIM}
     * @return the claimed deliveries, oldest first
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the limit is out of range
     */
    public List<Delivery> claimAny(int limit) {
        return EdoviaClient.await(claimAnyAsync(limit));
    }

    /**
     * Async form of {@link #claimAny(int)}.
     *
     * @param limit how many to claim, from 1 to {@value #MAX_CLAIM}
     * @return a future with the claimed deliveries
     * @throws IllegalArgumentException if the limit is out of range
     */
    public CompletableFuture<List<Delivery>> claimAnyAsync(int limit) {
        if (limit < 1 || limit > MAX_CLAIM) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_CLAIM);
        }
        client.requireKey();
        return client.callback(claimRequest("/deliveries/claim?limit=" + limit, null));
    }

    /**
     * Claims everything waiting for any of these players in one call: pass everyone online. A
     * {@link #poller() DeliveryPoller} does this every interval, and gives and reports them too.
     *
     * <p>Needs Edovia 0.34 or newer. Older versions ignore the list and claim for anyone.
     *
     * @param players the players, at most {@value #MAX_PLAYERS}; an empty list claims nothing
     * @return the claimed deliveries, oldest first, at most {@value #MAX_CLAIM}
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the list is too long or a player breaks the API's limits
     */
    public List<Delivery> claimFor(Collection<OnlinePlayer> players) {
        return EdoviaClient.await(claimForAsync(players));
    }

    /**
     * Async form of {@link #claimFor(Collection)}.
     *
     * @param players the players, at most {@value #MAX_PLAYERS}
     * @return a future with the claimed deliveries
     * @throws IllegalArgumentException if the list is too long or a player breaks the API's limits
     */
    public CompletableFuture<List<Delivery>> claimForAsync(Collection<OnlinePlayer> players) {
        Objects.requireNonNull(players, "players");
        Map<String, Object> body = playersBody(players);
        client.requireKey();
        if (players.isEmpty()) {
            return client.callback(CompletableFuture.completedFuture(Collections.emptyList()));
        }
        return client.callback(claimRequest("/deliveries/claim", body));
    }

    /**
     * Starts setting up a {@link DeliveryPoller}, which claims rewards on a background thread and
     * hands each one to your code.
     *
     * @return a new poller builder
     */
    public DeliveryPoller.Builder poller() {
        return new DeliveryPoller.Builder(client);
    }

    /**
     * Gives a player everything waiting for them: collects it, runs your handler for each delivery
     * and tells Edovia what happened. No delivery is ever given twice, see {@link Deliveries}.
     *
     * <p>The handler runs on the {@link EdoviaClient.Builder#callbackExecutor(java.util.concurrent.Executor)
     * callback executor} when one is set (usually your game thread), otherwise on an HTTP thread.
     * The future completes right after the handlers ran, on the same thread. Don't wait for it
     * (with {@code join()}) on the game thread, since the handler needs that thread.
     *
     * <pre>{@code
     * edovia.deliveries().giveAsync(player.getId(), player.getName(), delivery -> give(player, delivery))
     *         .thenAccept(result -> {
     *             if (result.isEmpty()) {
     *                 player.sendMessage("You have nothing waiting.");
     *             }
     *         });
     * }</pre>
     *
     * <p>Needs Edovia 0.65 or newer.
     *
     * @param id your game's ID for the player, or {@code null} to go by name only
     * @param name the player's name
     * @param handler gives a delivery and says what happened
     * @return a future with how many were given, put back and failed; it fails with an
     *     {@link EdoviaException} if Edovia couldn't be reached, and then nothing was given
     * @throws IllegalArgumentException if the ID or name breaks the API's limits
     */
    public CompletableFuture<GiveResult> giveAsync(String id, String name, DeliveryHandler handler) {
        Players.checkPlayer(id, name);
        Objects.requireNonNull(handler, "handler");
        client.requireKey();
        CompletableFuture<GiveResult> done = new CompletableFuture<>();
        handout("/deliveries/claim", Collections.singletonMap("player", Players.body(id, name)))
                .thenCompose(handout -> handout.start().thenAccept(allowed -> giveThenReport(handout, allowed, handler, done)))
                .whenComplete((ignored, error) -> {
                    if (error != null) {
                        client.callback(Compat.<GiveResult>failedFuture(unwrap(error)))
                                .whenComplete((none, failure) -> done.completeExceptionally(failure));
                    }
                });
        return done;
    }

    /**
     * Gives everything waiting for a player with a numeric ID. See
     * {@link #giveAsync(String, String, DeliveryHandler)}.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @param handler gives a delivery and says what happened
     * @return a future with how many were given, put back and failed
     */
    public CompletableFuture<GiveResult> giveAsync(long id, String name, DeliveryHandler handler) {
        return giveAsync(Long.toString(id), name, handler);
    }

    private void giveThenReport(Handout handout, List<Delivery> allowed, DeliveryHandler handler,
                                CompletableFuture<GiveResult> done) {
        Runnable give = () -> {
            Handout.Results results = handout.give(allowed, handler, Deliveries::logFailure);
            handout.report(results).whenComplete((ignored, error) -> {
                if (error != null) {
                    logFailure(error);
                }
            });
            done.complete(results.summary());
        };
        Executor executor = client.callbackExecutor();
        if (executor == null) {
            give.run();
            return;
        }
        try {
            executor.execute(give);
        } catch (RejectedExecutionException shuttingDown) {
            handout.release(allowed, "The game server was shutting down");
            throw shuttingDown;
        }
    }

    private static void logFailure(Throwable error) {
        Log.warn("Edovia deliveries: " + unwrap(error).getMessage());
    }

    static Throwable unwrap(Throwable error) {
        return error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
    }

    /** Claims for these players, or for anyone when {@code null}, to be given by the poller. */
    CompletableFuture<Handout> handout(Collection<OnlinePlayer> players) {
        return players == null
                ? handout("/deliveries/claim?limit=" + MAX_CLAIM, null)
                : handout("/deliveries/claim", playersBody(players));
    }

    private CompletableFuture<Handout> handout(String path, Object body) {
        // One key per claim, the same on its retries: a retried claim gets the same deliveries back.
        String key = "claim-" + UUID.randomUUID();
        return client.transport().request("POST", path, body, true, Collections.singletonMap("Idempotency-Key", key))
                .thenApply(data -> new Handout(client, key, toList(data)));
    }

    private CompletableFuture<List<Delivery>> claimRequest(String path, Object body) {
        return handout(path, body).thenApply(Handout::claimed);
    }

    private static Map<String, Object> playersBody(Collection<OnlinePlayer> players) {
        if (players.size() > MAX_PLAYERS) {
            throw new IllegalArgumentException("At most " + MAX_PLAYERS + " players fit in one claim");
        }
        List<Object> body = new ArrayList<>(players.size());
        for (OnlinePlayer player : players) {
            Objects.requireNonNull(player, "player");
            body.add(Players.body(player.id(), player.name()));
        }
        return Collections.singletonMap("players", body);
    }

    /**
     * Confirms that a delivery was given. Safe to repeat: confirming twice changes nothing.
     *
     * @param deliveryId the delivery's {@link Delivery#id() ID}
     * @return the delivery, now {@code delivered}
     * @throws EdoviaApiException with {@link EdoviaApiException#CONFLICT} if the team cancelled it
     *     in the meantime, or {@link EdoviaApiException#NOT_FOUND} if it isn't this server's
     * @throws EdoviaException if the call failed
     */
    public Delivery confirm(String deliveryId) {
        return EdoviaClient.await(confirmAsync(deliveryId));
    }

    /**
     * Async form of {@link #confirm(String)}.
     *
     * @param deliveryId the delivery's ID
     * @return a future with the delivery
     * @throws IllegalArgumentException if the ID isn't a delivery ID
     */
    public CompletableFuture<Delivery> confirmAsync(String deliveryId) {
        String path = "/deliveries/" + checkId(deliveryId) + "/confirm";
        client.requireKey();
        return client.callback(client.transport().request("POST", path, null, true)
                .thenApply(data -> toDelivery(EdoviaClient.asMap(data))));
    }

    /**
     * Reports that a delivery couldn't be given.
     *
     * @param deliveryId the delivery's {@link Delivery#id() ID}
     * @param reason why, shown to the team; at most 255 characters, or {@code null}
     * @param retry {@code true} to put it back in the queue for next time (for example, a full
     *     inventory), {@code false} to mark it failed for the team to look at
     * @return the delivery
     * @throws EdoviaException if the call failed
     */
    public Delivery fail(String deliveryId, String reason, boolean retry) {
        return EdoviaClient.await(failAsync(deliveryId, reason, retry));
    }

    /**
     * Async form of {@link #fail(String, String, boolean)}.
     *
     * @param deliveryId the delivery's ID
     * @param reason why, or {@code null}
     * @param retry whether to put it back in the queue
     * @return a future with the delivery
     * @throws IllegalArgumentException if the ID isn't a delivery ID or the reason is too long
     */
    public CompletableFuture<Delivery> failAsync(String deliveryId, String reason, boolean retry) {
        String path = "/deliveries/" + checkId(deliveryId) + "/fail";
        if (reason != null && reason.length() > 255) {
            throw new IllegalArgumentException("reason is at most 255 characters");
        }
        client.requireKey();
        Map<String, Object> body = new LinkedHashMap<>();
        if (reason != null) {
            body.put("reason", reason);
        }
        body.put("retry", retry);
        return client.callback(client.transport().request("POST", path, body, true)
                .thenApply(data -> toDelivery(EdoviaClient.asMap(data))));
    }

    private static String checkId(String deliveryId) {
        if (deliveryId == null || !DELIVERY_ID.matcher(deliveryId).matches()) {
            throw new IllegalArgumentException("A delivery ID is a 26-character ULID");
        }
        return deliveryId.toLowerCase();
    }

    static List<Delivery> toList(Object data) {
        if (!(data instanceof List)) {
            throw new EdoviaException("Edovia sent an unexpected response");
        }
        List<Delivery> deliveries = new ArrayList<>();
        for (Object entry : (List<?>) data) {
            deliveries.add(toDelivery(EdoviaClient.asMap(entry)));
        }
        return Collections.unmodifiableList(deliveries);
    }

    static Delivery toDelivery(Map<?, ?> data) {
        Map<?, ?> player = data.get("player") instanceof Map ? (Map<?, ?>) data.get("player") : Collections.emptyMap();
        List<DeliveryItem> items = new ArrayList<>();
        if (data.get("items") instanceof List) {
            for (Object item : (List<?>) data.get("items")) {
                if (item instanceof Map) {
                    Map<?, ?> map = (Map<?, ?>) item;
                    items.add(new DeliveryItem(EdoviaClient.string(map, "id"), EdoviaClient.intOr(map, "amount", 0)));
                }
            }
        }
        return new Delivery(
                EdoviaClient.string(data, "id"),
                EdoviaClient.string(player, "id"),
                EdoviaClient.string(player, "name"),
                EdoviaClient.string(data, "label"),
                items,
                EdoviaClient.string(data, "source"),
                EdoviaClient.string(data, "ref"),
                EdoviaClient.string(data, "status"),
                EdoviaClient.intOr(data, "attempts", 0),
                EdoviaClient.instant(data, "claimed_until"),
                EdoviaClient.instant(data, "delivered_at"),
                EdoviaClient.instant(data, "created_at"));
    }
}
