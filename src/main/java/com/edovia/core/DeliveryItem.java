package com.edovia.core;

/**
 * One item of a {@link Delivery}.
 *
 * @param id the item ID as the server team entered it, such as {@code 995}; your game decides what
 *     it means
 * @param amount how many, at least 1
 */
public record DeliveryItem(String id, int amount) {

    /**
     * Returns the item ID as a number, for games with numeric item IDs.
     *
     * @return the item ID
     * @throws NumberFormatException if the ID isn't a whole number
     */
    public int idAsInt() {
        return Integer.parseInt(id);
    }
}