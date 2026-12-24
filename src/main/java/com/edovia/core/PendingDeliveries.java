package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;

/**
 * How many deliveries are waiting to be claimed on your server, as of a heartbeat. Edovia sends it
 * in every heartbeat reply (Edovia 0.41 or newer), so you can tell staff or players that rewards
 * are waiting without claiming them.
 *
 * <pre>{@code
 * edovia.heartbeats()
 *         .onlinePlayers(() -> World.getPlayers().size())
 *         .onSuccess(status -> status.pending().ifPresent(pending -> {
 *             if (pending.votes() > 0) {
 *                 World.broadcast(pending.votes() + " vote rewards are waiting. Type ::claim!");
 *             }
 *         }))
 *         .start();
 * }</pre>
 */
public final class PendingDeliveries {

    /** Nothing waiting. */
    public static final PendingDeliveries NONE = new PendingDeliveries(0, 0, Collections.emptyMap());

    private final int total;
    private final int players;
    private final Map<String, Integer> bySource;

    /**
     * Copies the per-source counts.
     *
     * @param total deliveries waiting
     * @param players how many different players they are for
     * @param bySource the count per source
     */
    public PendingDeliveries(int total, int players, Map<String, Integer> bySource) {
        bySource = Compat.copyOf(bySource);
        this.total = total;
        this.players = players;
        this.bySource = bySource;
    }

    /**
     * Returns deliveries waiting, from every source.
     *
     * @return deliveries waiting
     */
    public int total() {
        return total;
    }

    /**
     * Returns how many different players they are for.
     *
     * @return how many different players they are for
     */
    public int players() {
        return players;
    }

    /**
     * Returns the count per {@link Delivery#source() source}: {@code vote}, {@code store} and
     * {@code manual} (rewards sent from the dashboard).
     *
     * @return the count per source
     */
    public Map<String, Integer> bySource() {
        return bySource;
    }

    /**
     * Returns how many deliveries from one source are waiting.
     *
     * @param source a {@link Delivery#source() source}, such as {@code vote}
     * @return the count, 0 if none
     */
    public int from(String source) {
        return bySource.getOrDefault(source, 0);
    }

    /**
     * Returns how many vote rewards are waiting.
     *
     * @return the count
     */
    public int votes() {
        return from("vote");
    }

    /**
     * Returns how many store purchases are waiting.
     *
     * @return the count
     */
    public int purchases() {
        return from("store");
    }

    /**
     * Returns how many rewards your team sent from the dashboard are waiting.
     *
     * @return the count
     */
    public int manual() {
        return from("manual");
    }

    /**
     * Returns whether nothing is waiting.
     *
     * @return {@code true} if the total is 0
     */
    public boolean isEmpty() {
        return total == 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PendingDeliveries)) {
            return false;
        }
        PendingDeliveries other = (PendingDeliveries) o;
        return total == other.total
                && players == other.players
                && Objects.equals(bySource, other.bySource);
    }

    @Override
    public int hashCode() {
        return Objects.hash(total, players, bySource);
    }

    @Override
    public String toString() {
        return "PendingDeliveries[total=" + total + ", players=" + players + ", bySource=" + bySource + "]";
    }
}
