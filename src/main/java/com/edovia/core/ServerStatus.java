package com.edovia.core;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * A server's live status, as Edovia last saw it.
 */
public final class ServerStatus {

    private final boolean online;
    private final int onlinePlayers;
    private final Integer maxPlayers;
    private final String version;
    private final boolean maintenance;
    private final Instant lastHeartbeatAt;
    private final PendingDeliveries pendingDeliveries;

    /**
     * Creates it from its values.
     *
     * @param online {@code true} if a heartbeat arrived in the last 5 minutes
     * @param onlinePlayers players online; 0 when the server is offline
     * @param maxPlayers the player cap the server reported, or {@code null} if it didn't send one
     * @param version the game server version it reported, or {@code null}
     * @param maintenance {@code true} if the server reported it is in maintenance
     * @param lastHeartbeatAt when the last heartbeat arrived, or {@code null} if it never sent one
     * @param pendingDeliveries deliveries waiting to be claimed; only in the reply to a heartbeat
     *     (Edovia 0.41 or newer), {@code null} otherwise. See {@link #pending()}.
     */
    public ServerStatus(boolean online, int onlinePlayers, Integer maxPlayers, String version, boolean maintenance,
                        Instant lastHeartbeatAt, PendingDeliveries pendingDeliveries) {
        this.online = online;
        this.onlinePlayers = onlinePlayers;
        this.maxPlayers = maxPlayers;
        this.version = version;
        this.maintenance = maintenance;
        this.lastHeartbeatAt = lastHeartbeatAt;
        this.pendingDeliveries = pendingDeliveries;
    }

    /**
     * Returns {@code true} if a heartbeat arrived in the last 5 minutes.
     *
     * @return {@code true} if a heartbeat arrived in the last 5 minutes
     */
    public boolean online() {
        return online;
    }

    /**
     * Returns players online; 0 when the server is offline.
     *
     * @return players online
     */
    public int onlinePlayers() {
        return onlinePlayers;
    }

    /**
     * Returns the player cap the server reported, or {@code null} if it didn't send one.
     *
     * @return the player cap the server reported
     */
    public Integer maxPlayers() {
        return maxPlayers;
    }

    /**
     * Returns the game server version it reported, or {@code null}.
     *
     * @return the game server version it reported
     */
    public String version() {
        return version;
    }

    /**
     * Returns {@code true} if the server reported it is in maintenance.
     *
     * @return {@code true} if the server reported it is in maintenance
     */
    public boolean maintenance() {
        return maintenance;
    }

    /**
     * Returns when the last heartbeat arrived, or {@code null} if it never sent one.
     *
     * @return when the last heartbeat arrived
     */
    public Instant lastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    /**
     * Returns deliveries waiting to be claimed; only in the reply to a heartbeat (Edovia 0.41 or
     * newer), {@code null} otherwise. See {@link #pending()}.
     *
     * @return deliveries waiting to be claimed
     */
    public PendingDeliveries pendingDeliveries() {
        return pendingDeliveries;
    }

    /**
     * Creates a status without a pending deliveries count, as before 0.7.0.
     *
     * @param online {@code true} if a heartbeat arrived in the last 5 minutes
     * @param onlinePlayers players online
     * @param maxPlayers the player cap, or {@code null}
     * @param version the game server version, or {@code null}
     * @param maintenance {@code true} if in maintenance
     * @param lastHeartbeatAt when the last heartbeat arrived, or {@code null}
     */
    public ServerStatus(boolean online, int onlinePlayers, Integer maxPlayers, String version,
                        boolean maintenance, Instant lastHeartbeatAt) {
        this(online, onlinePlayers, maxPlayers, version, maintenance, lastHeartbeatAt, null);
    }

    /**
     * Returns how many deliveries are waiting to be claimed, when this status is the reply to a
     * heartbeat.
     *
     * @return the pending deliveries, or empty for a status from {@link EdoviaClient#server()} or an
     *         older Edovia
     */
    public Optional<PendingDeliveries> pending() {
        return Optional.ofNullable(pendingDeliveries);
    }

    /**
     * Returns the reported player cap, if any.
     *
     * @return the player cap
     */
    public Optional<Integer> maxPlayersIfSet() {
        return Optional.ofNullable(maxPlayers);
    }

    /**
     * Returns when the last heartbeat arrived, if ever.
     *
     * @return the time of the last heartbeat
     */
    public Optional<Instant> lastHeartbeat() {
        return Optional.ofNullable(lastHeartbeatAt);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ServerStatus)) {
            return false;
        }
        ServerStatus other = (ServerStatus) o;
        return online == other.online
                && onlinePlayers == other.onlinePlayers
                && Objects.equals(maxPlayers, other.maxPlayers)
                && Objects.equals(version, other.version)
                && maintenance == other.maintenance
                && Objects.equals(lastHeartbeatAt, other.lastHeartbeatAt)
                && Objects.equals(pendingDeliveries, other.pendingDeliveries);
    }

    @Override
    public int hashCode() {
        return Objects.hash(online, onlinePlayers, maxPlayers, version, maintenance, lastHeartbeatAt, pendingDeliveries);
    }

    @Override
    public String toString() {
        return "ServerStatus[online=" + online + ", onlinePlayers=" + onlinePlayers
                + ", maxPlayers=" + maxPlayers + ", version=" + version + ", maintenance=" + maintenance
                + ", lastHeartbeatAt=" + lastHeartbeatAt + ", pendingDeliveries=" + pendingDeliveries + "]";
    }
}
