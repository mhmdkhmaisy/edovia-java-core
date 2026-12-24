package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The store as players see it on the website, from {@link Store#catalog()}.
 */
public final class StoreCatalog {

    private final boolean open;
    private final boolean canBuy;
    private final String currency;
    private final String notice;
    private final String storeUrl;
    private final List<StoreCategory> categories;
    private final List<StoreProduct> products;
    private final Instant fetchedAt;

    /**
     * Copies the lists.
     *
     * @param open {@code true} if the store is open
     * @param canBuy {@code true} if players can check out now
     * @param currency the store's currency
     * @param notice the team's note, or {@code null}
     * @param storeUrl the website store, or {@code null}
     * @param categories the categories that have products
     * @param products what is for sale
     * @param fetchedAt when this catalog was read
     */
    public StoreCatalog(boolean open, boolean canBuy, String currency, String notice, String storeUrl,
                        List<StoreCategory> categories, List<StoreProduct> products, Instant fetchedAt) {
        categories = Compat.copyOf(categories);
        products = Compat.copyOf(products);
        this.open = open;
        this.canBuy = canBuy;
        this.currency = currency;
        this.notice = notice;
        this.storeUrl = storeUrl;
        this.categories = categories;
        this.products = products;
        this.fetchedAt = fetchedAt;
    }

    /**
     * Returns {@code true} if the store is open and has something for sale. A closed store has no
     * categories or products.
     *
     * @return {@code true} if the store is open
     */
    public boolean open() {
        return open;
    }

    /**
     * Returns {@code true} if players can check out now (a payment method is connected).
     *
     * @return {@code true} if players can check out now
     */
    public boolean canBuy() {
        return canBuy;
    }

    /**
     * Returns the store's currency, such as {@code USD}.
     *
     * @return the store's currency
     */
    public String currency() {
        return currency;
    }

    /**
     * Returns the team's note shown at the top of the store, or {@code null}.
     *
     * @return the team's note
     */
    public String notice() {
        return notice;
    }

    /**
     * Returns the website store, or {@code null} if the website has no store page.
     *
     * @return the website store
     */
    public String storeUrl() {
        return storeUrl;
    }

    /**
     * Returns the categories that have products, in the team's order.
     *
     * @return the categories that have products
     */
    public List<StoreCategory> categories() {
        return categories;
    }

    /**
     * Returns what is for sale, featured first, then in the team's order.
     *
     * @return what is for sale
     */
    public List<StoreProduct> products() {
        return products;
    }

    /**
     * Returns when this catalog was read from Edovia.
     *
     * @return when this catalog was read
     */
    public Instant fetchedAt() {
        return fetchedAt;
    }

    /**
     * Returns the products in a category.
     *
     * @param category the category
     * @return its products, in store order
     */
    public List<StoreProduct> productsIn(StoreCategory category) {
        return Compat.filter(products, p -> category.id().equals(p.categoryId()));
    }

    /**
     * Returns the products that are in no category.
     *
     * @return those products, in store order
     */
    public List<StoreProduct> uncategorized() {
        return Compat.filter(products, p -> p.categoryId() == null);
    }

    /**
     * Returns the products on sale now.
     *
     * @return those products, in store order
     */
    public List<StoreProduct> onSale() {
        return Compat.filter(products, StoreProduct::onSale);
    }

    /**
     * Returns the featured products.
     *
     * @return those products, in store order
     */
    public List<StoreProduct> featured() {
        return Compat.filter(products, StoreProduct::featured);
    }

    /**
     * Finds a product by its ID or slug.
     *
     * @param idOrSlug the product's ID, or its slug such as {@code gold-membership}
     * @return the product, if it's for sale
     */
    public Optional<StoreProduct> product(String idOrSlug) {
        return products.stream()
                .filter(p -> p.id().equalsIgnoreCase(idOrSlug) || p.slug().equalsIgnoreCase(idOrSlug))
                .findFirst();
    }

    /**
     * Finds a category by its ID or slug.
     *
     * @param idOrSlug the category's ID or slug
     * @return the category, if it has products
     */
    public Optional<StoreCategory> category(String idOrSlug) {
        return categories.stream()
                .filter(c -> c.id().equalsIgnoreCase(idOrSlug) || c.slug().equalsIgnoreCase(idOrSlug))
                .findFirst();
    }

    /**
     * Returns the website store link, if the website has a store page.
     *
     * @return the link
     */
    public Optional<String> link() {
        return Optional.ofNullable(storeUrl);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof StoreCatalog)) {
            return false;
        }
        StoreCatalog other = (StoreCatalog) o;
        return open == other.open
                && canBuy == other.canBuy
                && Objects.equals(currency, other.currency)
                && Objects.equals(notice, other.notice)
                && Objects.equals(storeUrl, other.storeUrl)
                && Objects.equals(categories, other.categories)
                && Objects.equals(products, other.products)
                && Objects.equals(fetchedAt, other.fetchedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(open, canBuy, currency, notice, storeUrl, categories, products, fetchedAt);
    }

    @Override
    public String toString() {
        return "StoreCatalog[open=" + open + ", canBuy=" + canBuy + ", currency=" + currency
                + ", notice=" + notice + ", storeUrl=" + storeUrl + ", categories=" + categories
                + ", products=" + products + ", fetchedAt=" + fetchedAt + "]";
    }
}
