package com.edovia.core;

import java.time.Instant;

/**
 * A player as Edovia knows them, returned by {@link Players#login(String, String)} and
 * {@link Players#logout(String, String)}.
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
public record Player(
        String id,
        String gameId,
        String name,
        boolean online,
        Instant firstSeenAt,
        Instant lastSeenAt,
        long playtimeSeconds,
        int sessions) {
}