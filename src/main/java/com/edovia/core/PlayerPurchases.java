package com.edovia.core;

import java.time.Instant;
import java.util.List;

/**
 * What a player spent in the store, from {@link Purchases#player(String)}. Only money kept counts:
 * paid orders minus refunds. Use it for donator ranks.
 *
 * @param player the name asked about
 * @param currency the store's currency now
 * @param spent what they spent, one entry per currency they paid in; empty if nothing
 * @param ordersCount how many paid orders
 * @param firstPaidAt their first paid order, or {@code null}
 * @param lastPaidAt their latest paid order, or {@code null}
 * @param recentOrders their latest paid orders, newest first, at most 10
 */
public record PlayerPurchases(String player, String currency, List<Money> spent, int ordersCount,
                              Instant firstPaidAt, Instant lastPaidAt, List<Order> recentOrders) {

    /**
     * Makes the lists unmodifiable.
     *
     * @param player the name asked about
     * @param currency the store's currency
     * @param spent what they spent per currency
     * @param ordersCount how many paid orders
     * @param firstPaidAt their first paid order, or {@code null}
     * @param lastPaidAt their latest paid order, or {@code null}
     * @param recentOrders their latest orders
     */
    public PlayerPurchases {
        spent = spent == null ? List.of() : List.copyOf(spent);
        recentOrders = recentOrders == null ? List.of() : List.copyOf(recentOrders);
    }

    /**
     * Returns what they spent in the store's currency, which is what donator ranks usually go by.
     *
     * @return the amount; zero if they never paid in that currency
     */
    public Money totalSpent() {
        return spentIn(currency);
    }

    /**
     * Returns what they spent in one currency.
     *
     * @param currency the ISO 4217 code, such as {@code USD}
     * @return the amount; zero if they never paid in that currency
     */
    public Money spentIn(String currency) {
        for (Money money : spent) {
            if (money.currency().equalsIgnoreCase(currency)) {
                return money;
            }
        }
        return new Money(currency, 0, null);
    }

    /**
     * One paid order.
     *
     * @param id the order's ID, the same as a store delivery's {@link Delivery#ref()}
     * @param reference the short reference the player sees, such as {@code EDV-8K2M4Q}
     * @param status {@code paid} or {@code partially_refunded}
     * @param total what was paid, minus refunds
     * @param paidAt when it was paid
     * @param items what was bought
     */
    public record Order(String id, String reference, String status, Money total, Instant paidAt, List<Item> items) {

        /**
         * Makes the item list unmodifiable.
         *
         * @param id the order's ID
         * @param reference the short reference
         * @param status the status
         * @param total what was paid
         * @param paidAt when it was paid
         * @param items what was bought
         */
        public Order {
            items = items == null ? List.of() : List.copyOf(items);
        }
    }

    /**
     * A product in an order.
     *
     * @param name the product's name when it was bought
     * @param quantity how many
     */
    public record Item(String name, int quantity) {
    }
}
