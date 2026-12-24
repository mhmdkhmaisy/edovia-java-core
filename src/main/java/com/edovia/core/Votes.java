package com.edovia.core;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Reads votes: where a player can vote now, their totals, and the top voters. Get it from
 * {@link EdoviaClient#votes()}. Every call needs the {@code votes:read} ability and Edovia 0.34 or
 * newer.
 *
 * <p>Vote rewards themselves arrive as {@link Delivery deliveries}. Toplists report only the
 * player's name, so votes are matched by name, ignoring case.
 *
 * <pre>{@code
 * // ::vote
 * edovia.votes().playerAsync(player.getName()).thenAccept(status -> World.submit(() -> {
 *     if (!status.canVote()) {
 *         player.sendMessage("You've voted everywhere. Thanks! Votes this month: " + status.thisMonth());
 *         return;
 *     }
 *     status.availableSites().forEach(site -> player.openUrl(site.voteUrl()));
 * }));
 * }</pre>
 */
public final class Votes {

    /** The most rows {@link #top(Period, int)} returns. */
    public static final int MAX_TOP = 100;

    private final EdoviaClient client;

    Votes(EdoviaClient client) {
        this.client = client;
    }

    /**
     * Returns a player's vote totals and, for each vote site, their link and when they can vote
     * there again.
     *
     * @param name the player's name
     * @return their votes
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the name breaks the API's limits
     */
    public VoteStatus player(String name) {
        return EdoviaClient.await(playerAsync(name));
    }

    /**
     * Async form of {@link #player(String)}.
     *
     * @param name the player's name
     * @return a future with their votes
     * @throws IllegalArgumentException if the name breaks the API's limits
     */
    public CompletableFuture<VoteStatus> playerAsync(String name) {
        Players.checkPlayer(null, name);
        client.requireKey();
        return client.callback(client.transport().request("GET", "/votes/player?name=" + encode(name.trim()), null, true)
                .thenApply(data -> toStatus(EdoviaClient.asMap(data))));
    }

    /**
     * Returns the players with the most votes in the period, most first.
     *
     * @param period the time span
     * @param limit how many, from 1 to {@value #MAX_TOP}
     * @return the top voters
     * @throws EdoviaException if the call failed
     * @throws IllegalArgumentException if the limit is out of range
     */
    public List<TopVoter> top(Period period, int limit) {
        return EdoviaClient.await(topAsync(period, limit));
    }

    /**
     * Async form of {@link #top(Period, int)}.
     *
     * @param period the time span
     * @param limit how many, from 1 to {@value #MAX_TOP}
     * @return a future with the top voters
     * @throws IllegalArgumentException if the limit is out of range
     */
    public CompletableFuture<List<TopVoter>> topAsync(Period period, int limit) {
        String query = topQuery(period, limit, MAX_TOP);
        client.requireKey();
        return client.callback(client.transport().request("GET", "/votes/top?" + query, null, true)
                .thenApply(data -> {
                    List<TopVoter> rows = new ArrayList<>();
                    for (Map<?, ?> row : list(EdoviaClient.asMap(data).get("players"))) {
                        rows.add(new TopVoter(EdoviaClient.string(row, "name"), EdoviaClient.intOr(row, "votes", 0),
                                EdoviaClient.instant(row, "last_voted_at")));
                    }
                    return Collections.unmodifiableList(rows);
                }));
    }

    static String topQuery(Period period, int limit, int max) {
        Objects.requireNonNull(period, "period");
        if (limit < 1 || limit > max) {
            throw new IllegalArgumentException("limit must be between 1 and " + max);
        }
        return "period=" + period.value() + "&limit=" + limit;
    }

    static String encode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("Every Java has UTF-8", e);
        }
    }

    static List<Map<?, ?>> list(Object value) {
        List<Map<?, ?>> rows = new ArrayList<>();
        if (value instanceof List) {
            for (Object entry : (List<?>) value) {
                if (entry instanceof Map) {
                    rows.add((Map<?, ?>) entry);
                }
            }
        }
        return rows;
    }

    private static VoteStatus toStatus(Map<?, ?> data) {
        List<VoteStatus.Site> sites = new ArrayList<>();
        for (Map<?, ?> site : list(data.get("sites"))) {
            sites.add(new VoteStatus.Site(
                    EdoviaClient.string(site, "id"),
                    EdoviaClient.string(site, "name"),
                    EdoviaClient.string(site, "vote_url"),
                    EdoviaClient.intOr(site, "cooldown_hours", 0),
                    EdoviaClient.instant(site, "last_voted_at"),
                    EdoviaClient.instant(site, "next_vote_at"),
                    Boolean.TRUE.equals(site.get("can_vote"))));
        }
        return new VoteStatus(
                EdoviaClient.string(data, "player"),
                EdoviaClient.intOr(data, "total", 0),
                EdoviaClient.intOr(data, "this_month", 0),
                EdoviaClient.instant(data, "last_voted_at"),
                Boolean.TRUE.equals(data.get("can_vote")),
                sites);
    }
}
