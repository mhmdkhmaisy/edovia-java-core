package com.edovia.core;

import java.util.Objects;

/**
 * What a {@link DeliveryHandler} did with a delivery. Return one of {@link #delivered()},
 * {@link #retryLater(String)} or {@link #failed(String)}.
 *
 * @param type what happened
 * @param reason why it wasn't given, shown to your team; {@code null} for {@link Type#DELIVERED}
 */
public record DeliveryOutcome(Type type, String reason) {

    private static final DeliveryOutcome DELIVERED = new DeliveryOutcome(Type.DELIVERED, null);

    /** What happened to a delivery. */
    public enum Type {
        /** The items were given. The poller remembers the ID and confirms it. */
        DELIVERED,
        /** Not now (the player logged out, or their inventory is full). It goes back to the queue. */
        RETRY_LATER,
        /** It can't be given. Your team sees it as failed on the dashboard and can retry or cancel it. */
        FAILED
    }

    /**
     * Checks the values.
     *
     * @param type what happened
     * @param reason why, at most 255 characters, or {@code null}
     */
    public DeliveryOutcome {
        Objects.requireNonNull(type, "type");
        if (reason != null && reason.length() > 255) {
            reason = reason.substring(0, 255);
        }
    }

    /**
     * The items were given.
     *
     * @return the outcome
     */
    public static DeliveryOutcome delivered() {
        return DELIVERED;
    }

    /**
     * Not now: put it back in the queue, so the next poll or claim picks it up again.
     *
     * @param reason why, such as {@code Inventory full}, or {@code null}
     * @return the outcome
     */
    public static DeliveryOutcome retryLater(String reason) {
        return new DeliveryOutcome(Type.RETRY_LATER, reason);
    }

    /**
     * It can't be given, for example the item doesn't exist. Your team sees it as failed.
     *
     * @param reason why, shown to your team, or {@code null}
     * @return the outcome
     */
    public static DeliveryOutcome failed(String reason) {
        return new DeliveryOutcome(Type.FAILED, reason);
    }
}
