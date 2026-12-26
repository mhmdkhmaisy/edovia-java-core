package com.edovia.core;

import java.time.Instant;
import java.util.Objects;

/**
 * A row of the top voters, from {@link Votes#top(Period, int)}.
 */
public final class TopVoter {

    private final String name;
    private final int votes;
    private final Instant lastVotedAt;

    /**
     * Creates it from its values.
     *
     * @param name the player's name
     * @param votes their votes in the period
     * @param lastVotedAt their latest vote
     */
    public TopVoter(String name, int votes, Instant lastVotedAt) {
        this.name = name;
        this.votes = votes;
        this.lastVotedAt = lastVotedAt;
    }

    /**
     * Returns the player's name.
     *
     * @return the player's name
     */
    public String name() {
        return name;
    }

    /**
     * Returns their votes in the period.
     *
     * @return their votes in the period
     */
    public int votes() {
        return votes;
    }

    /**
     * Returns their latest vote.
     *
     * @return their latest vote
     */
    public Instant lastVotedAt() {
        return lastVotedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TopVoter)) {
            return false;
        }
        TopVoter other = (TopVoter) o;
        return Objects.equals(name, other.name)
                && votes == other.votes
                && Objects.equals(lastVotedAt, other.lastVotedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, votes, lastVotedAt);
    }

    @Override
    public String toString() {
        return "TopVoter[name=" + name + ", votes=" + votes + ", lastVotedAt=" + lastVotedAt + "]";
    }
}
