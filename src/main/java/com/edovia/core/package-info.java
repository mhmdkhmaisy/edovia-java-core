/**
 * The Edovia Java client.
 *
 * <p>In a game server, start with {@link com.edovia.core.EdoviaGame}: it reports your status and players
 * and hands out rewards with a few lines of code. For single calls, use {@link com.edovia.core.EdoviaClient}:
 *
 * <pre>{@code
 * EdoviaClient edovia = EdoviaClient.create(System.getenv("EDOVIA_SERVER_KEY"));
 *
 * // Report status every 60 seconds on a background thread:
 * edovia.startHeartbeats(() -> world.getPlayers().size());
 *
 * // Or send one yourself:
 * edovia.heartbeat(42);
 *
 * // Players and rewards:
 * edovia.players().loginAsync(player.getId(), player.getName());
 * edovia.deliveries().giveAsync(player.getId(), player.getName(), delivery -> give(player, delivery));
 * }</pre>
 *
 * <p>Everything public in this package is a stable contract and follows semantic versioning.
 * Classes in {@code com.edovia.core.internal} are not, and may change in any release.
 */
package com.edovia.core;