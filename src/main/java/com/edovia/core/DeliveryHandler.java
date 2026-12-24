package com.edovia.core;

/**
 * Gives one delivery in game, for a {@link DeliveryPoller} or
 * {@link Deliveries#giveAsync(String, String, DeliveryHandler)}. It runs on the client's
 * {@link EdoviaClient.Builder#callbackExecutor(java.util.concurrent.Executor) callback executor}
 * when one is set (usually your game thread), otherwise on the poller's own thread or an HTTP thread.
 *
 * <pre>{@code
 * DeliveryHandler handler = delivery -> {
 *     Player player = World.findPlayer(delivery.playerName());
 *     if (player == null) {
 *         return DeliveryOutcome.retryLater("Logged out");
 *     }
 *     if (player.getInventory().freeSlots() < delivery.items().size()) {
 *         player.sendMessage("Make room in your inventory for: " + delivery.label());
 *         return DeliveryOutcome.retryLater("Inventory full");
 *     }
 *     delivery.items().forEach(item -> player.getInventory().add(item.idAsInt(), item.amount()));
 *     return DeliveryOutcome.delivered();
 * };
 * }</pre>
 *
 * <p>If it throws, the delivery is marked failed with the error message, so it is never given
 * twice by accident. Your team can retry it from the dashboard.
 */
@FunctionalInterface
public interface DeliveryHandler {

    /**
     * Gives the delivery, or says why not.
     *
     * @param delivery what to give and to whom
     * @return what happened; never {@code null}
     * @throws Exception if something went wrong; the delivery is then marked failed
     */
    DeliveryOutcome handle(Delivery delivery) throws Exception;
}
