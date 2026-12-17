package com.edovia.core;

/**
 * The time span of a leaderboard, such as {@link Votes#top(Period, int)}.
 */
public enum Period {
    /** The calendar month so far, in UTC. */
    MONTH("month"),
    /** The last 7 days. */
    WEEK("week"),
    /** All time. */
    ALL("all");

    private final String value;

    Period(String value) {
        this.value = value;
    }

    /**
     * Returns the value the API uses.
     *
     * @return {@code month}, {@code week} or {@code all}
     */
    public String value() {
        return value;
    }
}
