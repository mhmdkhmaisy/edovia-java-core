package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Reports who plays on your server, so Edovia can show players, sessions and playtime. Get it from
 * {@link EdoviaClient#players()}. Every call needs the {@code players:write} ability.
 *
 * <pre>{@code
 * // On login and logout, from the game thread:
 * edovia.players().loginAsync(player.getId(), player.getName());
 * edovia.players().logoutAsync(player.getId(), player.getName());
 *
 * // After a restart, or now and then, send everyone online so Edovia catches up:
 * edovia.players().syncAsync(world.getPlayers().stream()
 *         .map(p -> OnlinePlayer.of(p.getId(), p.getName()))
 *         .collect(Collectors.toList()));
 * }</pre>
 *
 * <p>Pass your game's permanent player ID when it has one, so a name change keeps the same player.
 * Every call is safe to repeat.
 */
public final class Players {

    /** The most players {@link #sync(Collection)} takes at once. */
    public static final int MAX_SYNC = 5000;

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_.:@-]{1,100}");

    private final EdoviaClient client;

    Players(EdoviaClient client) {
        this.client = client;
    }

    /**
     * Reports that a player logged in.
     *
     * @param id your game's ID for the player, or {@code null} to identify them by name
     * @param name the player's name
     * @return the player
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the ID or name breaks the API's limits
     */
    public Player login(String id, String name) {
        return EdoviaClient.await(loginAsync(id, name));
    }

    /**
     * Reports that a player with a numeric ID logged in.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return the player
     * @throws EdoviaException if the call failed
     */
    public Player login(long id, String name) {
        return login(Long.toString(id), name);
    }

    /**
     * Async form of {@link #login(String, String)}.
     *
     * @param id your game's ID for the player, or {@code null}
     * @param name the player's name
     * @return a future with the player
     */
    public CompletableFuture<Player> loginAsync(String id, String name) {
        return send("/players/login", id, name);
    }

    /**
     * Async form of {@link #login(long, String)}.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return a future with the player
     */
    public CompletableFuture<Player> loginAsync(long id, String name) {
        return loginAsync(Long.toString(id), name);
    }

    /**
     * Reports that a player logged out.
     *
     * @param id your game's ID for the player, or {@code null} to identify them by name
     * @param name the player's name
     * @return the player
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the ID or name breaks the API's limits
     */
    public Player logout(String id, String name) {
        return EdoviaClient.await(logoutAsync(id, name));
    }

    /**
     * Reports that a player with a numeric ID logged out.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return the player
     * @throws EdoviaException if the call failed
     */
    public Player logout(long id, String name) {
        return logout(Long.toString(id), name);
    }

    /**
     * Async form of {@link #logout(String, String)}.
     *
     * @param id your game's ID for the player, or {@code null}
     * @param name the player's name
     * @return a future with the player
     */
    public CompletableFuture<Player> logoutAsync(String id, String name) {
        return send("/players/logout", id, name);
    }

    /**
     * Async form of {@link #logout(long, String)}.
     *
     * @param id your game's ID for the player
     * @param name the player's name
     * @return a future with the player
     */
    public CompletableFuture<Player> logoutAsync(long id, String name) {
        return logoutAsync(Long.toString(id), name);
    }

    /**
     * Sends the full list of players online. Players in the list are logged in, and everyone else
     * is logged out. Send it after a restart, or every few minutes, to correct any missed login or
     * logout. An empty list logs everyone out.
     *
     * @param online everyone online now, at most {@value #MAX_SYNC}
     * @return what changed
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the list is too long
     */
    public SyncResult sync(Collection<OnlinePlayer> online) {
        return EdoviaClient.await(syncAsync(online));
    }

    /**
     * Async form of {@link #sync(Collection)}.
     *
     * @param online everyone online now
     * @return a future with what changed
     * @throws IllegalArgumentException if the list is too long
     */
    public CompletableFuture<SyncResult> syncAsync(Collection<OnlinePlayer> online) {
        Objects.requireNonNull(online, "online");
        if (online.size() > MAX_SYNC) {
            throw new IllegalArgumentException("sync takes at most " + MAX_SYNC + " players");
        }
        client.requireKey();
        List<Object> players = new ArrayList<>(online.size());
        for (OnlinePlayer player : online) {
            players.add(body(Objects.requireNonNull(player, "player").id(), player.name()));
        }
        return client.callback(client.transport().request("PUT", "/players/online", Collections.singletonMap("players", players), true)
                .thenApply(data -> {
                    Map<?, ?> map = EdoviaClient.asMap(data);
                    return new SyncResult(
                            EdoviaClient.intOr(map, "online", 0),
                            EdoviaClient.intOr(map, "logged_in", 0),
                            EdoviaClient.intOr(map, "logged_out", 0));
                }));
    }

    private CompletableFuture<Player> send(String path, String id, String name) {
        checkPlayer(id, name);
        client.requireKey();
        return client.callback(client.transport().request("POST", path, body(id, name), true)
                .thenApply(data -> toPlayer(EdoviaClient.asMap(data))));
    }

    static Map<String, Object> body(String id, String name) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (id != null) {
            body.put("id", id);
        }
        body.put("name", name);
        return body;
    }

    static void checkPlayer(String id, String name) {
        if (id != null && !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("A player ID is 1 to 100 letters, digits or _ . : @ -");
        }
        if (name == null || Compat.isBlank(name) || name.length() > 64) {
            throw new IllegalArgumentException("A player name is 1 to 64 characters");
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new IllegalArgumentException("A player name can't contain control characters");
            }
        }
    }

    static Player toPlayer(Map<?, ?> data) {
        return new Player(
                EdoviaClient.string(data, "id"),
                EdoviaClient.string(data, "game_id"),
                EdoviaClient.string(data, "name"),
                Boolean.TRUE.equals(data.get("online")),
                EdoviaClient.instant(data, "first_seen_at"),
                EdoviaClient.instant(data, "last_seen_at"),
                data.get("playtime_seconds") instanceof Number ? ((Number) data.get("playtime_seconds")).longValue() : 0L,
                EdoviaClient.intOr(data, "sessions", 0));
    }
}
