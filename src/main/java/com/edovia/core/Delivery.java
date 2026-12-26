package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Something to give a player in game: a reward sent from the dashboard, a vote reward or a store
 * purchase. Your {@link DeliveryHandler} receives these and gives the items.
 */
public final class Delivery {

    private final String id;
    private final String playerId;
    private final String playerName;
    private final String label;
    private final List<DeliveryItem> items;
    private final String source;
    private final String ref;
    private final String status;
    private final int attempts;
    private final Instant claimedUntil;
    private final Instant deliveredAt;
    private final Instant createdAt;

    /**
     * Makes the item list unmodifiable.
     *
     * @param id the delivery's ID
     * @param playerId the player's ID, or {@code null}
     * @param playerName the player's name
     * @param label what it's for
     * @param items what to give
     * @param source where it came from
     * @param ref the order ID for {@code store}, the vote ID for {@code vote}, otherwise {@code null}
     * @param status its status
     * @param attempts how many times it has been claimed
     * @param claimedUntil when the claim runs out, or {@code null}
     * @param deliveredAt when it was confirmed, or {@code null}
     * @param createdAt when it was queued
     */
    public Delivery(String id, String playerId, String playerName, String label, List<DeliveryItem> items,
                    String source, String ref, String status, int attempts, Instant claimedUntil,
                    Instant deliveredAt, Instant createdAt) {
        items = Compat.copyOf(items);
        this.id = id;
        this.playerId = playerId;
        this.playerName = playerName;
        this.label = label;
        this.items = items;
        this.source = source;
        this.ref = ref;
        this.status = status;
        this.attempts = attempts;
        this.claimedUntil = claimedUntil;
        this.deliveredAt = deliveredAt;
        this.createdAt = createdAt;
    }

    /**
     * Returns the delivery's ID (a ULID), which never changes.
     *
     * @return the delivery's ID
     */
    public String id() {
        return id;
    }

    /**
     * Returns the player's ID in your game, or {@code null} if the delivery is addressed by name.
     *
     * @return the player's ID
     */
    public String playerId() {
        return playerId;
    }

    /**
     * Returns the player's name.
     *
     * @return the player's name
     */
    public String playerName() {
        return playerName;
    }

    /**
     * Returns what it's for, such as {@code Vote reward}; you can show it to the player.
     *
     * @return what it's for
     */
    public String label() {
        return label;
    }

    /**
     * Returns what to give, never empty.
     *
     * @return what to give
     */
    public List<DeliveryItem> items() {
        return items;
    }

    /**
     * Returns where it came from: {@code manual}, {@code vote} or {@code store}.
     *
     * @return where it came from
     */
    public String source() {
        return source;
    }

    /**
     * Returns where it came from there: the order ID for {@code store} (the same as
     * {@link PlayerPurchases.Order#id()}), the vote ID for {@code vote}, or {@code null}. Older
     * Edovia versions always send {@code null}.
     *
     * @return the order ID for {@code store}, the vote ID for {@code vote}, otherwise {@code null}
     */
    public String ref() {
        return ref;
    }

    /**
     * Returns {@code pending}, {@code claimed}, {@code giving}, {@code unconfirmed} (needs checking
     * by the team), {@code delivered}, {@code failed} or {@code cancelled}.
     *
     * @return its status
     */
    public String status() {
        return status;
    }

    /**
     * Returns how many times it has been claimed.
     *
     * @return how many times it has been claimed
     */
    public int attempts() {
        return attempts;
    }

    /**
     * Returns when the current claim runs out and the delivery goes back to the queue, or
     * {@code null}.
     *
     * @return when the claim runs out
     */
    public Instant claimedUntil() {
        return claimedUntil;
    }

    /**
     * Returns when it was confirmed, or {@code null}.
     *
     * @return when it was confirmed
     */
    public Instant deliveredAt() {
        return deliveredAt;
    }

    /**
     * Returns when it was queued.
     *
     * @return when it was queued
     */
    public Instant createdAt() {
        return createdAt;
    }

    /**
     * Returns whether this is a store purchase.
     *
     * @return {@code true} if {@link #source()} is {@code store}
     */
    public boolean isPurchase() {
        return "store".equals(source);
    }

    /**
     * Returns whether this is a vote reward.
     *
     * @return {@code true} if {@link #source()} is {@code vote}
     */
    public boolean isVoteReward() {
        return "vote".equals(source);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Delivery)) {
            return false;
        }
        Delivery other = (Delivery) o;
        return Objects.equals(id, other.id)
                && Objects.equals(playerId, other.playerId)
                && Objects.equals(playerName, other.playerName)
                && Objects.equals(label, other.label)
                && Objects.equals(items, other.items)
                && Objects.equals(source, other.source)
                && Objects.equals(ref, other.ref)
                && Objects.equals(status, other.status)
                && attempts == other.attempts
                && Objects.equals(claimedUntil, other.claimedUntil)
                && Objects.equals(deliveredAt, other.deliveredAt)
                && Objects.equals(createdAt, other.createdAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, playerId, playerName, label, items, source, ref, status, attempts, claimedUntil, deliveredAt, createdAt);
    }

    @Override
    public String toString() {
        return "Delivery[id=" + id + ", playerId=" + playerId + ", playerName=" + playerName
                + ", label=" + label + ", items=" + items + ", source=" + source + ", ref=" + ref
                + ", status=" + status + ", attempts=" + attempts + ", claimedUntil=" + claimedUntil
                + ", deliveredAt=" + deliveredAt + ", createdAt=" + createdAt + "]";
    }
}
