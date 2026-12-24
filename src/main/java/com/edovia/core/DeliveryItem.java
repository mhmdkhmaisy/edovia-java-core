package com.edovia.core;

import java.util.Objects;

/**
 * One item of a {@link Delivery}.
 */
public final class DeliveryItem {

    private final String id;
    private final int amount;

    /**
     * Creates it from its values.
     *
     * @param id the item ID as the server team entered it, such as {@code 995}; your game decides
     *     what it means
     * @param amount how many, at least 1
     */
    public DeliveryItem(String id, int amount) {
        this.id = id;
        this.amount = amount;
    }

    /**
     * Returns the item ID as the server team entered it, such as {@code 995}; your game decides
     * what it means.
     *
     * @return the item ID as the server team entered it
     */
    public String id() {
        return id;
    }

    /**
     * Returns how many, at least 1.
     *
     * @return how many, at least 1
     */
    public int amount() {
        return amount;
    }

    /**
     * Returns the item ID as a number, for games with numeric item IDs.
     *
     * @return the item ID
     * @throws NumberFormatException if the ID isn't a whole number
     */
    public int idAsInt() {
        return Integer.parseInt(id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DeliveryItem)) {
            return false;
        }
        DeliveryItem other = (DeliveryItem) o;
        return Objects.equals(id, other.id)
                && amount == other.amount;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, amount);
    }

    @Override
    public String toString() {
        return "DeliveryItem[id=" + id + ", amount=" + amount + "]";
    }
}
