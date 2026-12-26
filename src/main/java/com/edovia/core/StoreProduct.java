package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Something for sale in the store, from {@link StoreCatalog#products()}.
 */
public final class StoreProduct {

    private final String id;
    private final String slug;
    private final String name;
    private final String description;
    private final String categoryId;
    private final Money price;
    private final Sale sale;
    private final boolean featured;
    private final int maxQuantity;
    private final List<DeliveryItem> items;
    private final String imageUrl;
    private final String url;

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
    public StoreProduct(String id, String slug, String name, String description, String categoryId, Money price,
                        Sale sale, boolean featured, int maxQuantity, List<DeliveryItem> items, String imageUrl,
                        String url) {
        items = Compat.copyOf(items);
        this.id = id;
        this.slug = slug;
        this.name = name;
        this.description = description;
        this.categoryId = categoryId;
        this.price = price;
        this.sale = sale;
        this.featured = featured;
        this.maxQuantity = maxQuantity;
        this.items = items;
        this.imageUrl = imageUrl;
        this.url = url;
    }

    /**
     * Returns the product's ID; a store delivery's items come from the product with this ID.
     *
     * @return the product's ID
     */
    public String id() {
        return id;
    }

    /**
     * Returns its short name in links.
     *
     * @return its short name in links
     */
    public String slug() {
        return slug;
    }

    /**
     * Returns its name.
     *
     * @return its name
     */
    public String name() {
        return name;
    }

    /**
     * Returns its description in Markdown, or {@code null}. {@link #plainDescription()} gives it
     * without the Markdown, for chat or a game interface.
     *
     * @return its description in Markdown
     */
    public String description() {
        return description;
    }

    /**
     * Returns the {@link StoreCategory#id() category} it is in, or {@code null}.
     *
     * @return the category it is in
     */
    public String categoryId() {
        return categoryId;
    }

    /**
     * Returns its normal price.
     *
     * @return its normal price
     */
    public Money price() {
        return price;
    }

    /**
     * Returns the sale running on it now, or {@code null}. See {@link #currentPrice()}.
     *
     * @return the sale running on it now
     */
    public Sale sale() {
        return sale;
    }

    /**
     * Returns {@code true} if the team marked it featured; featured products come first.
     *
     * @return {@code true} if the team marked it featured
     */
    public boolean featured() {
        return featured;
    }

    /**
     * Returns the most a player can buy in one order.
     *
     * @return the most a player can buy in one order
     */
    public int maxQuantity() {
        return maxQuantity;
    }

    /**
     * Returns what the player gets, the same items its delivery will carry.
     *
     * @return what the player gets
     */
    public List<DeliveryItem> items() {
        return items;
    }

    /**
     * Returns its picture, or {@code null}.
     *
     * @return its picture
     */
    public String imageUrl() {
        return imageUrl;
    }

    /**
     * Returns the website store opened on this product, or {@code null} if the website has no store
     * page. Open it for the player to buy.
     *
     * @return its website store link
     */
    public String url() {
        return url;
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
     */
    public static final class Sale {

        private final String name;
        private final String label;
        private final Money price;
        private final Instant endsAt;

        /**
         * Creates it from its values.
         *
         * @param name the sale's name, such as {@code Winter sale}
         * @param label what it takes off, such as {@code 20% off}
         * @param price the product's price during the sale
         * @param endsAt when the sale ends, or {@code null} if it has no end
         */
        public Sale(String name, String label, Money price, Instant endsAt) {
            this.name = name;
            this.label = label;
            this.price = price;
            this.endsAt = endsAt;
        }

        /**
         * Returns the sale's name, such as {@code Winter sale}.
         *
         * @return the sale's name
         */
        public String name() {
            return name;
        }

        /**
         * Returns what it takes off, such as {@code 20% off}.
         *
         * @return what it takes off
         */
        public String label() {
            return label;
        }

        /**
         * Returns the product's price during the sale.
         *
         * @return the product's price during the sale
         */
        public Money price() {
            return price;
        }

        /**
         * Returns when the sale ends, or {@code null} if it has no end.
         *
         * @return when the sale ends
         */
        public Instant endsAt() {
            return endsAt;
        }

        /**
         * Returns when the sale ends, if it has an end.
         *
         * @return the end
         */
        public Optional<Instant> ends() {
            return Optional.ofNullable(endsAt);
        }
    

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Sale)) {
                return false;
            }
            Sale other = (Sale) o;
            return Objects.equals(name, other.name)
                    && Objects.equals(label, other.label)
                    && Objects.equals(price, other.price)
                    && Objects.equals(endsAt, other.endsAt);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, label, price, endsAt);
        }

        @Override
        public String toString() {
            return "Sale[name=" + name + ", label=" + label + ", price=" + price + ", endsAt=" + endsAt + "]";
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof StoreProduct)) {
            return false;
        }
        StoreProduct other = (StoreProduct) o;
        return Objects.equals(id, other.id)
                && Objects.equals(slug, other.slug)
                && Objects.equals(name, other.name)
                && Objects.equals(description, other.description)
                && Objects.equals(categoryId, other.categoryId)
                && Objects.equals(price, other.price)
                && Objects.equals(sale, other.sale)
                && featured == other.featured
                && maxQuantity == other.maxQuantity
                && Objects.equals(items, other.items)
                && Objects.equals(imageUrl, other.imageUrl)
                && Objects.equals(url, other.url);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, slug, name, description, categoryId, price, sale, featured, maxQuantity, items, imageUrl, url);
    }

    @Override
    public String toString() {
        return "StoreProduct[id=" + id + ", slug=" + slug + ", name=" + name + ", description=" + description
                + ", categoryId=" + categoryId + ", price=" + price + ", sale=" + sale
                + ", featured=" + featured + ", maxQuantity=" + maxQuantity + ", items=" + items
                + ", imageUrl=" + imageUrl + ", url=" + url + "]";
    }
}
