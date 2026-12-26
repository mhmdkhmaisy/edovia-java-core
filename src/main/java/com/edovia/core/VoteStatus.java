package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * A player's votes, from {@link Votes#player(String)}: their totals and where they can vote now.
 */
public final class VoteStatus {

    private final String player;
    private final int total;
    private final int thisMonth;
    private final Instant lastVotedAt;
    private final boolean canVote;
    private final List<Site> sites;

    /**
     * Makes the site list unmodifiable.
     *
     * @param player the name asked about
     * @param total votes ever
     * @param thisMonth votes this month
     * @param lastVotedAt their last vote, or {@code null}
     * @param canVote whether they can vote somewhere now
     * @param sites the vote sites
     */
    public VoteStatus(String player, int total, int thisMonth, Instant lastVotedAt, boolean canVote,
                      List<Site> sites) {
        sites = Compat.copyOf(sites);
        this.player = player;
        this.total = total;
        this.thisMonth = thisMonth;
        this.lastVotedAt = lastVotedAt;
        this.canVote = canVote;
        this.sites = sites;
    }

    /**
     * Returns the name asked about.
     *
     * @return the name asked about
     */
    public String player() {
        return player;
    }

    /**
     * Returns votes ever.
     *
     * @return votes ever
     */
    public int total() {
        return total;
    }

    /**
     * Returns votes this calendar month (UTC).
     *
     * @return votes this month
     */
    public int thisMonth() {
        return thisMonth;
    }

    /**
     * Returns their last vote, or {@code null} if they never voted.
     *
     * @return their last vote
     */
    public Instant lastVotedAt() {
        return lastVotedAt;
    }

    /**
     * Returns whether they can vote on at least one site now.
     *
     * @return whether they can vote somewhere now
     */
    public boolean canVote() {
        return canVote;
    }

    /**
     * Returns each enabled vote site, in the order the team set.
     *
     * @return the vote sites
     */
    public List<Site> sites() {
        return sites;
    }

    /**
     * Returns the sites they can vote on now, for example to list in a {@code ::vote} command.
     *
     * @return the sites whose cooldown has passed
     */
    public List<Site> availableSites() {
        return Compat.filter(sites, Site::canVote);
    }

    /**
     * One vote site, as it stands for this player.
     */
    public static final class Site {

        private final String id;
        private final String name;
        private final String voteUrl;
        private final int cooldownHours;
        private final Instant lastVotedAt;
        private final Instant nextVoteAt;
        private final boolean canVote;

        /**
         * Creates it from its values.
         *
         * @param id the site's ID
         * @param name the toplist's name, such as {@code RuneLocus}
         * @param voteUrl the toplist link with the player's name filled in; open it in their
         *     browser
         * @param cooldownHours hours between votes on this site
         * @param lastVotedAt their last vote here, or {@code null}
         * @param nextVoteAt when they can vote here again, or {@code null} if they can now
         * @param canVote whether they can vote here now
         */
        public Site(String id, String name, String voteUrl, int cooldownHours, Instant lastVotedAt,
                    Instant nextVoteAt, boolean canVote) {
            this.id = id;
            this.name = name;
            this.voteUrl = voteUrl;
            this.cooldownHours = cooldownHours;
            this.lastVotedAt = lastVotedAt;
            this.nextVoteAt = nextVoteAt;
            this.canVote = canVote;
        }

        /**
         * Returns the site's ID.
         *
         * @return the site's ID
         */
        public String id() {
            return id;
        }

        /**
         * Returns the toplist's name, such as {@code RuneLocus}.
         *
         * @return the toplist's name
         */
        public String name() {
            return name;
        }

        /**
         * Returns the toplist link with the player's name filled in; open it in their browser.
         *
         * @return the toplist link with the player's name filled in
         */
        public String voteUrl() {
            return voteUrl;
        }

        /**
         * Returns hours between votes on this site.
         *
         * @return hours between votes on this site
         */
        public int cooldownHours() {
            return cooldownHours;
        }

        /**
         * Returns their last vote here, or {@code null}.
         *
         * @return their last vote here
         */
        public Instant lastVotedAt() {
            return lastVotedAt;
        }

        /**
         * Returns when they can vote here again, or {@code null} if they can now.
         *
         * @return when they can vote here again
         */
        public Instant nextVoteAt() {
            return nextVoteAt;
        }

        /**
         * Returns whether they can vote here now.
         *
         * @return whether they can vote here now
         */
        public boolean canVote() {
            return canVote;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Site)) {
                return false;
            }
            Site other = (Site) o;
            return Objects.equals(id, other.id)
                    && Objects.equals(name, other.name)
                    && Objects.equals(voteUrl, other.voteUrl)
                    && cooldownHours == other.cooldownHours
                    && Objects.equals(lastVotedAt, other.lastVotedAt)
                    && Objects.equals(nextVoteAt, other.nextVoteAt)
                    && canVote == other.canVote;
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, name, voteUrl, cooldownHours, lastVotedAt, nextVoteAt, canVote);
        }

        @Override
        public String toString() {
            return "Site[id=" + id + ", name=" + name + ", voteUrl=" + voteUrl
                    + ", cooldownHours=" + cooldownHours + ", lastVotedAt=" + lastVotedAt
                    + ", nextVoteAt=" + nextVoteAt + ", canVote=" + canVote + "]";
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof VoteStatus)) {
            return false;
        }
        VoteStatus other = (VoteStatus) o;
        return Objects.equals(player, other.player)
                && total == other.total
                && thisMonth == other.thisMonth
                && Objects.equals(lastVotedAt, other.lastVotedAt)
                && canVote == other.canVote
                && Objects.equals(sites, other.sites);
    }

    @Override
    public int hashCode() {
        return Objects.hash(player, total, thisMonth, lastVotedAt, canVote, sites);
    }

    @Override
    public String toString() {
        return "VoteStatus[player=" + player + ", total=" + total + ", thisMonth=" + thisMonth
                + ", lastVotedAt=" + lastVotedAt + ", canVote=" + canVote + ", sites=" + sites + "]";
    }
}
