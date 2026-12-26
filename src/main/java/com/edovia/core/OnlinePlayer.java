package com.edovia.core;

import java.util.Objects;

/**
 * A player in the list sent to {@link Players#sync(java.util.Collection)}.
 */
public final class OnlinePlayer {

    private final String id;
    private final String name;

    /**
     * Checks the values.
     *
     * @param id your game's permanent ID for the player, or {@code null}
     * @param name the player's name
     * @throws IllegalArgumentException if the ID or name breaks the API's limits
     */
    public OnlinePlayer(String id, String name) {
        Players.checkPlayer(id, name);
        this.id = id;
        this.name = name;
    }

    /**
     * Returns your game's permanent ID for the player, or {@code null} to identify them by name.
     *
     * @return your game's permanent ID for the player
     */
    public String id() {
        return id;
    }

    /**
     * Returns the player's name, from 1 to 64 characters.
     *
     * @return the player's name
     */
    public String name() {
        return name;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof OnlinePlayer)) {
            return false;
        }
        OnlinePlayer other = (OnlinePlayer) o;
        return Objects.equals(id, other.id)
                && Objects.equals(name, other.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name);
    }

    @Override
    public String toString() {
        return "OnlinePlayer[id=" + id + ", name=" + name + "]";
    }
}
