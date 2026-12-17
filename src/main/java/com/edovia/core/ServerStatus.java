package com.edovia.core;

import java.time.Instant;
import java.util.Optional;

/**
 * A server's live status, as Edovia last saw it.
 *
 * @param online {@code true} if a heartbeat arrived in the last 5 minutes
 * @param onlinePlayers players online; 0 when the server is offline
 * @param maxPlayers the player cap the server reported, or {@code null} if it didn't send one
 * @param version the game server version it reported, or {@code null}
 * @param maintenance {@code true} if the server reported it is in maintenance
 * @param lastHeartbeatAt when the last heartbeat arrived, or {@code null} if it never sent one
 * @param pendingDeliveries deliveries waiting to be claimed; only in the reply to a heartbeat (Edovia
 *                          0.41 or newer), {@code null} otherwise. See {@link #pending()}.
 */
public record ServerStatus(
        boolean online,
        int onlinePlayers,
        Integer maxPlayers,
        String version,
        boolean maintenance,
        Instant lastHeartbeatAt,
        PendingDeliveries pendingDeliveries) {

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
}