package com.edovia.core;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Something for sale in the store, from {@link StoreCatalog#products()}.
 *
 * @param id the product's ID; a store delivery's items come from the product with this ID
 * @param slug its short name in links
 * @param name its name
 * @param description its description in Markdown, or {@code null}. {@link #plainDescription()}
 *                    gives it without the Markdown, for chat or a game interface.
 * @param categoryId the {@link StoreCategory#id() category} it is in, or {@code null}
 * @param price its normal price
 * @param sale the sale running on it now, or {@code null}. See {@link #currentPrice()}.
 * @param featured {@code true} if the team marked it featured; featured products come first
 * @param maxQuantity the most a player can buy in one order
 * @param items what the player gets, the same items its delivery will carry
 * @param imageUrl its picture, or {@code null}
 * @param url the website store opened on this product, or {@code null} if the website has no
 *            store page. Open it for the player to buy.
 */
public record StoreProduct(
        String id,
        String slug,
        String name,
        String description,
        String categoryId,
        Money price,
        Sale sale,
        boolean featured,
        int maxQuantity,
        List<DeliveryItem> items,
        String imageUrl,
        String url) {

    /**
     * Copies the items.
     *
     * @param id the product's ID
     * @param slug its short name in links
     * @param name its name
     * @param description its description in Markdown, or {@code null}
     * @param categoryId the category it is in, or {@code null}
     * @param price its normal price
     * @param sale the sale running on it now, or {@code null}
     * @param featured {@code true} if the team marked it featured
     * @param maxQuantity the most a player can buy in one order
     * @param items what the player gets
     * @param imageUrl its picture, or {@code null}
     * @param url its website store link, or {@code null}
     */
    public StoreProduct {
        items = items == null ? List.of() : List.copyOf(items);
    }

    /**
     * Returns whether a sale lowers its price now.
     *
     * @return {@code true} if on sale
     */
    public boolean onSale() {
        return sale != null;
    }

    /**
     * Returns what a player pays for one now: the sale price when on sale, otherwise the price.
     * A discount code at checkout can still lower it.
     *
     * @return the price now
     */
    public Money currentPrice() {
        return sale != null ? sale.price() : price;
    }

    /**
     * Returns the website link, if the website has a store page.
     *
     * @return the link to this product
     */
    public Optional<String> link() {
        return Optional.ofNullable(url);
    }

    /**
     * Returns the description without Markdown: no {@code **}, {@code _}, {@code #}, list marks or
     * link targets, and lines joined with spaces.
     *
     * @return the plain description, empty if there is none
     */
    public String plainDescription() {
        if (description == null) {
            return "";
        }
        return description
                .replaceAll("!?\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
                .replaceAll("(?m)^\\s{0,3}(#{1,6}|[-*+]|\\d+[.)]|>)\\s+", "")
                .replaceAll("(\\*\\*|__|\\*|_|~~|`)", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /**
     * A sale running on a product.
     *
     * @param name the sale's name, such as {@code Winter sale}
     * @param label what it takes off, such as {@code 20% off}
     * @param price the product's price during the sale
     * @param endsAt when the sale ends, or {@code null} if it has no end
     */
    public record Sale(String name, String label, Money price, Instant endsAt) {

        /**
         * Returns when the sale ends, if it has an end.
         *
         * @return the end
         */
        public Optional<Instant> ends() {
            return Optional.ofNullable(endsAt);
        }
    }
}
