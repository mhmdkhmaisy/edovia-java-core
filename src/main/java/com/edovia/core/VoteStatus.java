package com.edovia.core;

import java.time.Instant;
import java.util.List;

/**
 * A player's votes, from {@link Votes#player(String)}: their totals and where they can vote now.
 *
 * @param player the name asked about
 * @param total votes ever
 * @param thisMonth votes this calendar month (UTC)
 * @param lastVotedAt their last vote, or {@code null} if they never voted
 * @param canVote whether they can vote on at least one site now
 * @param sites each enabled vote site, in the order the team set
 */
public record VoteStatus(String player, int total, int thisMonth, Instant lastVotedAt, boolean canVote, List<Site> sites) {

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
    public VoteStatus {
        sites = sites == null ? List.of() : List.copyOf(sites);
    }

    /**
     * Returns the sites they can vote on now, for example to list in a {@code ::vote} command.
     *
     * @return the sites whose cooldown has passed
     */
    public List<Site> availableSites() {
        return sites.stream().filter(Site::canVote).toList();
    }

    /**
     * One vote site, as it stands for this player.
     *
     * @param id the site's ID
     * @param name the toplist's name, such as {@code RuneLocus}
     * @param voteUrl the toplist link with the player's name filled in; open it in their browser
     * @param cooldownHours hours between votes on this site
     * @param lastVotedAt their last vote here, or {@code null}
     * @param nextVoteAt when they can vote here again, or {@code null} if they can now
     * @param canVote whether they can vote here now
     */
    public record Site(String id, String name, String voteUrl, int cooldownHours, Instant lastVotedAt,
                       Instant nextVoteAt, boolean canVote) {
    }
}
