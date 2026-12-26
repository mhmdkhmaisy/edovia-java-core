package com.edovia.core;

import java.util.Objects;

/**
 * A row of the top donors, from {@link Purchases#topDonors(Period, int)}.
 */
public final class TopDonor {

    private final String name;
    private final Money spent;
    private final int orders;

    /**
     * Creates it from its values.
     *
     * @param name the player's name, as entered at checkout
     * @param spent what they spent in the period, in the store's currency, minus refunds
     * @param orders how many orders
     */
    public TopDonor(String name, Money spent, int orders) {
        this.name = name;
        this.spent = spent;
        this.orders = orders;
    }

    /**
     * Returns the player's name, as entered at checkout.
     *
     * @return the player's name, as entered at checkout
     */
    public String name() {
        return name;
    }

    /**
     * Returns what they spent in the period, in the store's currency, minus refunds.
     *
     * @return what they spent in the period
     */
    public Money spent() {
        return spent;
    }

    /**
     * Returns how many orders.
     *
     * @return how many orders
     */
    public int orders() {
        return orders;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TopDonor)) {
            return false;
        }
        TopDonor other = (TopDonor) o;
        return Objects.equals(name, other.name)
                && Objects.equals(spent, other.spent)
                && orders == other.orders;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, spent, orders);
    }

    @Override
    public String toString() {
        return "TopDonor[name=" + name + ", spent=" + spent + ", orders=" + orders + "]";
    }
}
