package com.edovia.core;

import java.time.Instant;
import java.util.List;

/**
 * Something to give a player in game: a reward sent from the dashboard, a vote reward or a store
 * purchase. Claim deliveries with {@link Deliveries#claim(String, String)}, give the items,
 * then {@link Deliveries#confirm(String) confirm} each one.
 *
 * @param id the delivery's ID (a ULID). It never changes, so you can store it to make sure the
 *     same delivery is never given twice
 * @param playerId the player's ID in your game, or {@code null} if the delivery is addressed by name
 * @param playerName the player's name
 * @param label what it's for, such as {@code Vote reward}; you can show it to the player
 * @param items what to give, never empty
 * @param source where it came from: {@code manual}, {@code vote} or {@code store}
 * @param ref where it came from there: the order ID for {@code store} (the same as
 *     {@link PlayerPurchases.Order#id()}), the vote ID for {@code vote}, or {@code null}. Older
 *     Edovia versions always send {@code null}
 * @param status {@code pending}, {@code claimed}, {@code delivered}, {@code failed} or {@code cancelled}
 * @param attempts how many times it has been claimed
 * @param claimedUntil when the current claim runs out and the delivery goes back to the queue, or
 *     {@code null}
 * @param deliveredAt when it was confirmed, or {@code null}
 * @param createdAt when it was queued
 */
public record Delivery(
        String id,
        String playerId,
        String playerName,
        String label,
        List<DeliveryItem> items,
        String source,
        String ref,
        String status,
        int attempts,
        Instant claimedUntil,
        Instant deliveredAt,
        Instant createdAt) {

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
    public Delivery {
        items = items == null ? List.of() : List.copyOf(items);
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
}