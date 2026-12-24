package com.edovia.core;

import java.util.Objects;

/**
 * What {@link Deliveries#giveAsync(String, String, DeliveryHandler)} did.
 */
public final class GiveResult {

    private final int given;
    private final int retryLater;
    private final int failed;

    /**
     * Creates it from its values.
     *
     * @param given how many deliveries your handler gave
     * @param retryLater how many it put back in the queue, for example because the inventory was
     *     full
     * @param failed how many can't be given; your team sees them on the dashboard
     */
    public GiveResult(int given, int retryLater, int failed) {
        this.given = given;
        this.retryLater = retryLater;
        this.failed = failed;
    }

    /**
     * Returns how many deliveries your handler gave.
     *
     * @return how many deliveries your handler gave
     */
    public int given() {
        return given;
    }

    /**
     * Returns how many it put back in the queue, for example because the inventory was full.
     *
     * @return how many it put back in the queue, for example because the inventory was full
     */
    public int retryLater() {
        return retryLater;
    }

    /**
     * Returns how many can't be given; your team sees them on the dashboard.
     *
     * @return how many can't be given
     */
    public int failed() {
        return failed;
    }

    /**
     * Returns whether nothing was waiting.
     *
     * @return {@code true} if there was no delivery to give
     */
    public boolean isEmpty() {
        return given == 0 && retryLater == 0 && failed == 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof GiveResult)) {
            return false;
        }
        GiveResult other = (GiveResult) o;
        return given == other.given
                && retryLater == other.retryLater
                && failed == other.failed;
    }

    @Override
    public int hashCode() {
        return Objects.hash(given, retryLater, failed);
    }

    @Override
    public String toString() {
        return "GiveResult[given=" + given + ", retryLater=" + retryLater + ", failed=" + failed + "]";
    }
}
