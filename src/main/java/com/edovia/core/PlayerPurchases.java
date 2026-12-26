package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * What a player spent in the store, from {@link Purchases#player(String)}. Only money kept counts:
 * paid orders minus refunds. Use it for donator ranks.
 */
public final class PlayerPurchases {

    private final String player;
    private final String currency;
    private final List<Money> spent;
    private final int ordersCount;
    private final Instant firstPaidAt;
    private final Instant lastPaidAt;
    private final List<Order> recentOrders;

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
    public PlayerPurchases(String player, String currency, List<Money> spent, int ordersCount, Instant firstPaidAt,
                           Instant lastPaidAt, List<Order> recentOrders) {
        spent = Compat.copyOf(spent);
        recentOrders = Compat.copyOf(recentOrders);
        this.player = player;
        this.currency = currency;
        this.spent = spent;
        this.ordersCount = ordersCount;
        this.firstPaidAt = firstPaidAt;
        this.lastPaidAt = lastPaidAt;
        this.recentOrders = recentOrders;
    }

    /**
     * Returns the name asked about.
     *
     * @return the name asked about
     */
    public String player() {
        return player;
    }

    /**
     * Returns the store's currency now.
     *
     * @return the store's currency
     */
    public String currency() {
        return currency;
    }

    /**
     * Returns what they spent, one entry per currency they paid in; empty if nothing.
     *
     * @return what they spent per currency
     */
    public List<Money> spent() {
        return spent;
    }

    /**
     * Returns how many paid orders.
     *
     * @return how many paid orders
     */
    public int ordersCount() {
        return ordersCount;
    }

    /**
     * Returns their first paid order, or {@code null}.
     *
     * @return their first paid order
     */
    public Instant firstPaidAt() {
        return firstPaidAt;
    }

    /**
     * Returns their latest paid order, or {@code null}.
     *
     * @return their latest paid order
     */
    public Instant lastPaidAt() {
        return lastPaidAt;
    }

    /**
     * Returns their latest paid orders, newest first, at most 10.
     *
     * @return their latest orders
     */
    public List<Order> recentOrders() {
        return recentOrders;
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
     */
    public static final class Order {

        private final String id;
        private final String reference;
        private final String status;
        private final Money total;
        private final Instant paidAt;
        private final List<Item> items;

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
        public Order(String id, String reference, String status, Money total, Instant paidAt, List<Item> items) {
            items = Compat.copyOf(items);
            this.id = id;
            this.reference = reference;
            this.status = status;
            this.total = total;
            this.paidAt = paidAt;
            this.items = items;
        }

        /**
         * Returns the order's ID, the same as a store delivery's {@link Delivery#ref()}.
         *
         * @return the order's ID
         */
        public String id() {
            return id;
        }

        /**
         * Returns the short reference the player sees, such as {@code EDV-8K2M4Q}.
         *
         * @return the short reference
         */
        public String reference() {
            return reference;
        }

        /**
         * Returns {@code paid} or {@code partially_refunded}.
         *
         * @return the status
         */
        public String status() {
            return status;
        }

        /**
         * Returns what was paid, minus refunds.
         *
         * @return what was paid
         */
        public Money total() {
            return total;
        }

        /**
         * Returns when it was paid.
         *
         * @return when it was paid
         */
        public Instant paidAt() {
            return paidAt;
        }

        /**
         * Returns what was bought.
         *
         * @return what was bought
         */
        public List<Item> items() {
            return items;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Order)) {
                return false;
            }
            Order other = (Order) o;
            return Objects.equals(id, other.id)
                    && Objects.equals(reference, other.reference)
                    && Objects.equals(status, other.status)
                    && Objects.equals(total, other.total)
                    && Objects.equals(paidAt, other.paidAt)
                    && Objects.equals(items, other.items);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, reference, status, total, paidAt, items);
        }

        @Override
        public String toString() {
            return "Order[id=" + id + ", reference=" + reference + ", status=" + status + ", total=" + total
                    + ", paidAt=" + paidAt + ", items=" + items + "]";
        }
    }

    /**
     * A product in an order.
     */
    public static final class Item {

        private final String name;
        private final int quantity;

        /**
         * Creates it from its values.
         *
         * @param name the product's name when it was bought
         * @param quantity how many
         */
        public Item(String name, int quantity) {
            this.name = name;
            this.quantity = quantity;
        }

        /**
         * Returns the product's name when it was bought.
         *
         * @return the product's name when it was bought
         */
        public String name() {
            return name;
        }

        /**
         * Returns how many.
         *
         * @return how many
         */
        public int quantity() {
            return quantity;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Item)) {
                return false;
            }
            Item other = (Item) o;
            return Objects.equals(name, other.name)
                    && quantity == other.quantity;
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, quantity);
        }

        @Override
        public String toString() {
            return "Item[name=" + name + ", quantity=" + quantity + "]";
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PlayerPurchases)) {
            return false;
        }
        PlayerPurchases other = (PlayerPurchases) o;
        return Objects.equals(player, other.player)
                && Objects.equals(currency, other.currency)
                && Objects.equals(spent, other.spent)
                && ordersCount == other.ordersCount
                && Objects.equals(firstPaidAt, other.firstPaidAt)
                && Objects.equals(lastPaidAt, other.lastPaidAt)
                && Objects.equals(recentOrders, other.recentOrders);
    }

    @Override
    public int hashCode() {
        return Objects.hash(player, currency, spent, ordersCount, firstPaidAt, lastPaidAt, recentOrders);
    }

    @Override
    public String toString() {
        return "PlayerPurchases[player=" + player + ", currency=" + currency + ", spent=" + spent
                + ", ordersCount=" + ordersCount + ", firstPaidAt=" + firstPaidAt
                + ", lastPaidAt=" + lastPaidAt + ", recentOrders=" + recentOrders + "]";
    }
}
