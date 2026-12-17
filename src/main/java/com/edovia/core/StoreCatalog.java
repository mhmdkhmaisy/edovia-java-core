package com.edovia.core;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The store as players see it on the website, from {@link Store#catalog()}.
 *
 * @param open {@code true} if the store is open and has something for sale. A closed store has no
 *             categories or products.
 * @param canBuy {@code true} if players can check out now (a payment method is connected)
 * @param currency the store's currency, such as {@code USD}
 * @param notice the team's note shown at the top of the store, or {@code null}
 * @param storeUrl the website store, or {@code null} if the website has no store page
 * @param categories the categories that have products, in the team's order
 * @param products what is for sale, featured first, then in the team's order
 * @param fetchedAt when this catalog was read from Edovia
 */
public record StoreCatalog(
        boolean open,
        boolean canBuy,
        String currency,
        String notice,
        String storeUrl,
        List<StoreCategory> categories,
        List<StoreProduct> products,
        Instant fetchedAt) {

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
    public StoreCatalog {
        categories = categories == null ? List.of() : List.copyOf(categories);
        products = products == null ? List.of() : List.copyOf(products);
    }

    /**
     * Returns the products in a category.
     *
     * @param category the category
     * @return its products, in store order
     */
    public List<StoreProduct> productsIn(StoreCategory category) {
        return products.stream().filter(p -> category.id().equals(p.categoryId())).toList();
    }

    /**
     * Returns the products that are in no category.
     *
     * @return those products, in store order
     */
    public List<StoreProduct> uncategorized() {
        return products.stream().filter(p -> p.categoryId() == null).toList();
    }

    /**
     * Returns the products on sale now.
     *
     * @return those products, in store order
     */
    public List<StoreProduct> onSale() {
        return products.stream().filter(StoreProduct::onSale).toList();
    }

    /**
     * Returns the featured products.
     *
     * @return those products, in store order
     */
    public List<StoreProduct> featured() {
        return products.stream().filter(StoreProduct::featured).toList();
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
}
