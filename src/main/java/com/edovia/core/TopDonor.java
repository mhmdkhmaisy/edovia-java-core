package com.edovia.core;

/**
 * A row of the top donors, from {@link Purchases#topDonors(Period, int)}.
 *
 * @param name the player's name, as entered at checkout
 * @param spent what they spent in the period, in the store's currency, minus refunds
 * @param orders how many orders
 */
public record TopDonor(String name, Money spent, int orders) {
}
