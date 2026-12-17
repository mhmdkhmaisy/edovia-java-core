package com.edovia.core;

import java.time.Instant;

/**
 * A row of the top voters, from {@link Votes#top(Period, int)}.
 *
 * @param name the player's name
 * @param votes their votes in the period
 * @param lastVotedAt their latest vote
 */
public record TopVoter(String name, int votes, Instant lastVotedAt) {
}
