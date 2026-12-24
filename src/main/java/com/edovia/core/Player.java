package com.edovia.core;

import java.time.Instant;
import java.util.Objects;

/**
 * A player as Edovia knows them, returned by {@link Players#login(String, String)} and
 * {@link Players#logout(String, String)}.
 */
public final class Player {

    private final String id;
    private final String gameId;
    private final String name;
    private final boolean online;
    private final Instant firstSeenAt;
    private final Instant lastSeenAt;
    private final long playtimeSeconds;
    private final int sessions;

    /**
     * Creates it from its values.
     *
     * @param id Edovia's ID for the player (a ULID)
     * @param gameId the ID your game reported, or {@code null} if the player is known by name only
     * @param name the latest name your game reported
     * @param online whether the player is online now
     * @param firstSeenAt when Edovia first saw the player
     * @param lastSeenAt when Edovia last saw the player
     * @param playtimeSeconds total time online, in seconds, not counting the current session
     * @param sessions how many sessions the player has had
     */
    public Player(String id, String gameId, String name, boolean online, Instant firstSeenAt, Instant lastSeenAt,
                  long playtimeSeconds, int sessions) {
        this.id = id;
        this.gameId = gameId;
        this.name = name;
        this.online = online;
        this.firstSeenAt = firstSeenAt;
        this.lastSeenAt = lastSeenAt;
        this.playtimeSeconds = playtimeSeconds;
        this.sessions = sessions;
    }

    /**
     * Returns Edovia's ID for the player (a ULID).
     *
     * @return Edovia's ID for the player (a ULID)
     */
    public String id() {
        return id;
    }

    /**
     * Returns the ID your game reported, or {@code null} if the player is known by name only.
     *
     * @return the ID your game reported
     */
    public String gameId() {
        return gameId;
    }

    /**
     * Returns the latest name your game reported.
     *
     * @return the latest name your game reported
     */
    public String name() {
        return name;
    }

    /**
     * Returns whether the player is online now.
     *
     * @return whether the player is online now
     */
    public boolean online() {
        return online;
    }

    /**
     * Returns when Edovia first saw the player.
     *
     * @return when Edovia first saw the player
     */
    public Instant firstSeenAt() {
        return firstSeenAt;
    }

    /**
     * Returns when Edovia last saw the player.
     *
     * @return when Edovia last saw the player
     */
    public Instant lastSeenAt() {
        return lastSeenAt;
    }

    /**
     * Returns total time online, in seconds, not counting the current session.
     *
     * @return total time online
     */
    public long playtimeSeconds() {
        return playtimeSeconds;
    }

    /**
     * Returns how many sessions the player has had.
     *
     * @return how many sessions the player has had
     */
    public int sessions() {
        return sessions;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Player)) {
            return false;
        }
        Player other = (Player) o;
        return Objects.equals(id, other.id)
                && Objects.equals(gameId, other.gameId)
                && Objects.equals(name, other.name)
                && online == other.online
                && Objects.equals(firstSeenAt, other.firstSeenAt)
                && Objects.equals(lastSeenAt, other.lastSeenAt)
                && playtimeSeconds == other.playtimeSeconds
                && sessions == other.sessions;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, gameId, name, online, firstSeenAt, lastSeenAt, playtimeSeconds, sessions);
    }

    @Override
    public String toString() {
        return "Player[id=" + id + ", gameId=" + gameId + ", name=" + name + ", online=" + online
                + ", firstSeenAt=" + firstSeenAt + ", lastSeenAt=" + lastSeenAt
                + ", playtimeSeconds=" + playtimeSeconds + ", sessions=" + sessions + "]";
    }
}
