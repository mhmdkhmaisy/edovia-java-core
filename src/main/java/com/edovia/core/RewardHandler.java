package com.edovia.core;

/**
 * Gives one reward in game, for {@link EdoviaGame}. It runs on your game thread, only for players
 * who are online, and at most once per reward unless it returned {@code false}.
 *
 * <pre>{@code
 * RewardHandler handler = (player, reward) -> {
 *     if (!hasRoom(player, reward.items())) {
 *         return false;                       // tried again later
 *     }
 *     for (DeliveryItem item : reward.items()) {
 *         addItem(player, item.idAsInt(), item.amount());
 *     }
 *     return true;                            // given, never handed out again
 * };
 * }</pre>
 */
@FunctionalInterface
public interface RewardHandler {

    /**
     * Gives the reward to the player.
     *
     * @param playerName the player, spelled the way you passed it to {@link EdoviaGame#login(String)}
     * @param reward what to give: its items, label and where it came from
     * @return {@code true} if the player has it now, {@code false} if nothing was given and it should be tried
     *     again later, such as when the inventory is full
     * @throws Exception if something went wrong; the reward is then marked failed for your team to look at
     */
    boolean give(String playerName, Delivery reward) throws Exception;
}
