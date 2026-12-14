package com.edovia.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * What a game server reports in a heartbeat. Immutable: each {@code with...} method returns a copy.
 *
 * <pre>{@code
 * Heartbeat hb = Heartbeat.of(42)
 *         .withMaxPlayers(2000)
 *         .withVersion("1.4.2");
 * edovia.heartbeat(hb);
 * }</pre>
 */
public final class Heartbeat {

    /** The largest player count the API accepts. */
    public static final int MAX_PLAYERS_LIMIT = 1_000_000;

    /** The longest version string the API accepts. */
    public static final int MAX_VERSION_LENGTH = 50;

    private final int onlinePlayers;
    private final Integer maxPlayers;
    private final String version;
    private final Boolean maintenance;

    private Heartbeat(int onlinePlayers, Integer maxPlayers, String version, Boolean maintenance) {
        this.onlinePlayers = checkCount("onlinePlayers", onlinePlayers);
        this.maxPlayers = maxPlayers == null ? null : checkCount("maxPlayers", maxPlayers);
        if (version != null && version.length() > MAX_VERSION_LENGTH) {
            throw new IllegalArgumentException("version must be at most " + MAX_VERSION_LENGTH + " characters");
        }
        this.version = version;
        this.maintenance = maintenance;
    }

    /**
     * Creates a heartbeat with only a player count.
     *
     * @param onlinePlayers players online, from 0 to {@value #MAX_PLAYERS_LIMIT}
     * @return the heartbeat
     * @throws IllegalArgumentException if the count is out of range
     */
    public static Heartbeat of(int onlinePlayers) {
        return new Heartbeat(onlinePlayers, null, null, null);
    }

    /**
     * Returns a copy with the server's player cap.
     *
     * @param maxPlayers the cap, from 0 to {@value #MAX_PLAYERS_LIMIT}, or {@code null} to leave it out
     * @return the new heartbeat
     */
    public Heartbeat withMaxPlayers(Integer maxPlayers) {
        return new Heartbeat(onlinePlayers, maxPlayers, version, maintenance);
    }

    /**
     * Returns a copy with the game server's version.
     *
     * @param version up to {@value #MAX_VERSION_LENGTH} characters, or {@code null} to leave it out
     * @return the new heartbeat
     */
    public Heartbeat withVersion(String version) {
        return new Heartbeat(onlinePlayers, maxPlayers, version, maintenance);
    }

    /**
     * Returns a copy that says whether the server is in maintenance.
     *
     * @param maintenance {@code true} while in maintenance, or {@code null} to leave it out
     * @return the new heartbeat
     */
    public Heartbeat withMaintenance(Boolean maintenance) {
        return new Heartbeat(onlinePlayers, maxPlayers, version, maintenance);
    }

    /**
     * Returns the player count.
     *
     * @return players online
     */
    public int onlinePlayers() {
        return onlinePlayers;
    }

    /**
     * Returns the player cap.
     *
     * @return the cap, or {@code null} if not set
     */
    public Integer maxPlayers() {
        return maxPlayers;
    }

    /**
     * Returns the game server version.
     *
     * @return the version, or {@code null} if not set
     */
    public String version() {
        return version;
    }

    /**
     * Returns the maintenance flag.
     *
     * @return the flag, or {@code null} if not set
     */
    public Boolean maintenance() {
        return maintenance;
    }

    Map<String, Object> toJson() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("online_players", onlinePlayers);
        if (maxPlayers != null) {
            body.put("max_players", maxPlayers);
        }
        if (version != null) {
            body.put("version", version);
        }
        if (maintenance != null) {
            body.put("maintenance", maintenance);
        }
        return body;
    }

    private static int checkCount(String name, int value) {
        if (value < 0 || value > MAX_PLAYERS_LIMIT) {
            throw new IllegalArgumentException(name + " must be between 0 and " + MAX_PLAYERS_LIMIT);
        }
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Heartbeat)) {
            return false;
        }
        Heartbeat other = (Heartbeat) o;
        return onlinePlayers == other.onlinePlayers
                && Objects.equals(maxPlayers, other.maxPlayers)
                && Objects.equals(version, other.version)
                && Objects.equals(maintenance, other.maintenance);
    }

    @Override
    public int hashCode() {
        return Objects.hash(onlinePlayers, maxPlayers, version, maintenance);
    }

    @Override
    public String toString() {
        return "Heartbeat{onlinePlayers=" + onlinePlayers + ", maxPlayers=" + maxPlayers
                + ", version=" + version + ", maintenance=" + maintenance + "}";
    }
}