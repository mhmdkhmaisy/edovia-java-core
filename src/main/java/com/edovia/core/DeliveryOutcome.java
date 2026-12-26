package com.edovia.core;

import java.util.Objects;

/**
 * What a {@link DeliveryHandler} did with a delivery. Return one of {@link #delivered()},
 * {@link #retryLater(String)} or {@link #failed(String)}.
 */
public final class DeliveryOutcome {

    private static final DeliveryOutcome DELIVERED = new DeliveryOutcome(Type.DELIVERED, null);

    private final Type type;
    private final String reason;

    /**
     * Checks the values.
     *
     * @param type what happened
     * @param reason why, at most 255 characters, or {@code null}
     */
    public DeliveryOutcome(Type type, String reason) {
        Objects.requireNonNull(type, "type");
        if (reason != null && reason.length() > 255) {
            reason = reason.substring(0, 255);
        }
        this.type = type;
        this.reason = reason;
    }

    /**
     * Returns what happened.
     *
     * @return what happened
     */
    public Type type() {
        return type;
    }

    /**
     * Returns why it wasn't given, shown to your team; {@code null} for {@link Type#DELIVERED}.
     *
     * @return why, at most 255 characters
     */
    public String reason() {
        return reason;
    }

    /** What happened to a delivery. */
    public enum Type {
        /** The items were given. Edovia never hands it out again. */
        DELIVERED,
        /** Not now (the player logged out, or their inventory is full). It goes back to the queue. */
        RETRY_LATER,
        /** It can't be given. Your team sees it as failed on the dashboard and can retry or cancel it. */
        FAILED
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DeliveryOutcome)) {
            return false;
        }
        DeliveryOutcome other = (DeliveryOutcome) o;
        return Objects.equals(type, other.type)
                && Objects.equals(reason, other.reason);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, reason);
    }

    @Override
    public String toString() {
        return "DeliveryOutcome[type=" + type + ", reason=" + reason + "]";
    }
}
