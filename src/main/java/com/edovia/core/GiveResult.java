package com.edovia.core;

/**
 * What {@link Deliveries#giveAsync(String, String, DeliveryHandler)} did.
 *
 * @param given how many deliveries your handler gave
 * @param retryLater how many it put back in the queue, for example because the inventory was full
 * @param failed how many can't be given; your team sees them on the dashboard
 */
public record GiveResult(int given, int retryLater, int failed) {

    /**
     * Returns whether nothing was waiting.
     *
     * @return {@code true} if there was no delivery to give
     */
    public boolean isEmpty() {
        return given == 0 && retryLater == 0 && failed == 0;
    }
}
