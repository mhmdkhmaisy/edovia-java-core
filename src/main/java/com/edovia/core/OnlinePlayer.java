package com.edovia.core;

import java.util.Objects;

/**
 * A player in the list sent to {@link Players#sync(java.util.Collection)}.
 *
 * @param id your game's permanent ID for the player, or {@code null} to identify them by name
 * @param name the player's name, from 1 to 64 characters
 */
public record OnlinePlayer(String id, String name) {

    /**
     * Checks the values.
     *
     * @param id your game's permanent ID for the player, or {@code null}
     * @param name the player's name
     * @throws IllegalArgumentException if the ID or name breaks the API's limits
     */
    public OnlinePlayer {
        Players.checkPlayer(id, name);
    }

    /**
     * A player with a numeric ID, as most game bases have.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return the player
     */
    public static OnlinePlayer of(long id, String name) {
        return new OnlinePlayer(Long.toString(id), name);
    }

    /**
     * A player with a text ID, such as a UUID.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return the player
     */
    public static OnlinePlayer of(String id, String name) {
        return new OnlinePlayer(Objects.requireNonNull(id, "id"), name);
    }

    /**
     * A player known only by name. Prefer an ID when your game has one: names can change.
     *
     * @param name the player's name
     * @return the player
     */
    public static OnlinePlayer named(String name) {
        return new OnlinePlayer(null, name);
    }
}