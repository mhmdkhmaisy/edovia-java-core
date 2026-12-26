package com.edovia.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Reads store purchases: what a player spent and the top donors, for donator ranks and
 * announcements. Get it from {@link EdoviaClient#purchases()}. Every call needs the
 * {@code purchases:read} ability and Edovia 0.34 or newer.
 *
 * <p>The purchases themselves arrive as {@link Delivery deliveries} with source {@code store}.
 * Orders are matched by the name entered at checkout, ignoring case. Only money kept counts: paid
 * orders minus refunds.
 *
 * <pre>{@code
 * // After giving a store delivery:
 * edovia.purchases().playerAsync(player.getName()).thenAccept(purchases -> World.submit(() -> {
 *     long cents = purchases.totalSpent().amount();
 *     if (cents >= 100_00) {
 *         player.setRank(Rank.SUPER_DONATOR);
 *     } else if (cents >= 10_00) {
 *         player.setRank(Rank.DONATOR);
 *     }
 * }));
 * }</pre>
 */
public final class Purchases {

    /** The most rows {@link #topDonors(Period, int)} returns. */
    public static final int MAX_TOP = 100;

    private final EdoviaClient client;

    Purchases(EdoviaClient client) {
        this.client = client;
    }

    /**
     * Returns what a player spent and their latest orders.
     *
     * @param name the player's name, as entered at checkout
     * @return their purchases
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the name breaks the API's limits
     */
    public PlayerPurchases player(String name) {
        return EdoviaClient.await(playerAsync(name));
    }

    /**
     * Async form of {@link #player(String)}.
     *
     * @param name the player's name
     * @return a future with their purchases
     * @throws IllegalArgumentException if the name breaks the API's limits
     */
    public CompletableFuture<PlayerPurchases> playerAsync(String name) {
        Players.checkPlayer(null, name);
        client.requireKey();
        return client.callback(client.transport().request("GET", "/purchases/player?name=" + Votes.encode(name.trim()), null, true)
                .thenApply(data -> toPurchases(EdoviaClient.asMap(data))));
    }

    /**
     * Returns the players who spent the most in the period, in the store's currency, most first.
     *
     * @param period the time span
     * @param limit how many, from 1 to {@value #MAX_TOP}
     * @return the top donors
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the limit is out of range
     */
    public List<TopDonor> topDonors(Period period, int limit) {
        return EdoviaClient.await(topDonorsAsync(period, limit));
    }

    /**
     * Async form of {@link #topDonors(Period, int)}.
     *
     * @param period the time span
     * @param limit how many, from 1 to {@value #MAX_TOP}
     * @return a future with the top donors
     * @throws IllegalArgumentException if the limit is out of range
     */
    public CompletableFuture<List<TopDonor>> topDonorsAsync(Period period, int limit) {
        String query = Votes.topQuery(period, limit, MAX_TOP);
        client.requireKey();
        return client.callback(client.transport().request("GET", "/purchases/top?" + query, null, true)
                .thenApply(data -> {
                    List<TopDonor> rows = new ArrayList<>();
                    for (Map<?, ?> row : Votes.list(EdoviaClient.asMap(data).get("players"))) {
                        rows.add(new TopDonor(EdoviaClient.string(row, "name"), toMoney(row.get("spent")),
                                EdoviaClient.intOr(row, "orders", 0)));
                    }
                    return Collections.unmodifiableList(rows);
                }));
    }

    static Money toMoney(Object value) {
        Map<?, ?> map = value instanceof Map ? (Map<?, ?>) value : Collections.emptyMap();
        Object amount = map.get("amount");
        String currency = EdoviaClient.string(map, "currency");
        return new Money(currency == null ? "USD" : currency, amount instanceof Number ? ((Number) amount).longValue() : 0,
                EdoviaClient.string(map, "formatted"));
    }

    private static PlayerPurchases toPurchases(Map<?, ?> data) {
        List<Money> spent = new ArrayList<>();
        if (data.get("spent") instanceof List) {
            for (Object entry : (List<?>) data.get("spent")) {
                spent.add(toMoney(entry));
            }
        }
        List<PlayerPurchases.Order> orders = new ArrayList<>();
        for (Map<?, ?> order : Votes.list(data.get("recent_orders"))) {
            List<PlayerPurchases.Item> items = new ArrayList<>();
            for (Map<?, ?> item : Votes.list(order.get("items"))) {
                items.add(new PlayerPurchases.Item(EdoviaClient.string(item, "name"), EdoviaClient.intOr(item, "quantity", 0)));
            }
            orders.add(new PlayerPurchases.Order(
                    EdoviaClient.string(order, "id"),
                    EdoviaClient.string(order, "reference"),
                    EdoviaClient.string(order, "status"),
                    toMoney(order.get("total")),
                    EdoviaClient.instant(order, "paid_at"),
                    items));
        }
        return new PlayerPurchases(
                EdoviaClient.string(data, "player"),
                EdoviaClient.string(data, "currency"),
                spent,
                EdoviaClient.intOr(data, "orders_count", 0),
                EdoviaClient.instant(data, "first_paid_at"),
                EdoviaClient.instant(data, "last_paid_at"),
                orders);
    }
}
