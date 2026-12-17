package com.edovia.core;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Reads the store catalog, to show the store in game. Get it from {@link EdoviaClient#store()}.
 * Any API key of the server works, because the catalog is what the website store shows anyway.
 * Needs Edovia 0.41 or newer.
 *
 * <p>Players still buy on the website: each {@link StoreProduct#url() product link} opens the
 * website store on that product, and nobody needs an Edovia account. What they buy arrives as a
 * {@link Delivery delivery} with source {@code store}.
 *
 * <pre>{@code
 * // ::store, reading the catalog at most once a minute however many players type it
 * edovia.store().catalogAsync(Duration.ofMinutes(1)).thenAccept(store -> {
 *     if (!store.open()) {
 *         player.sendMessage("The store is closed right now.");
 *         return;
 *     }
 *     for (StoreProduct product : store.products()) {
 *         String price = product.onSale()
 *                 ? product.currentPrice() + " (was " + product.price() + ", " + product.sale().label() + ")"
 *                 : product.price().toString();
 *         player.sendMessage(product.name() + ": " + price);
 *     }
 *     store.link().ifPresent(player::openUrl);
 * });
 * }</pre>
 */
public final class Store {

    private final EdoviaClient client;
    private final Object lock = new Object();
    private CompletableFuture<StoreCatalog> inFlight;
    private volatile StoreCatalog last;

    Store(EdoviaClient client) {
        this.client = client;
    }

    /**
     * Reads the catalog from Edovia now.
     *
     * @return the catalog
     * @throws EdoviaException if the call failed
     * @throws IllegalStateException if this client has no server API key
     */
    public StoreCatalog catalog() {
        return EdoviaClient.await(catalogAsync());
    }

    /**
     * Async form of {@link #catalog()}.
     *
     * @return a future with the catalog
     * @throws IllegalStateException if this client has no server API key
     */
    public CompletableFuture<StoreCatalog> catalogAsync() {
        client.requireKey();
        return client.callback(fetch());
    }

    /**
     * Returns the last catalog if it was read less than {@code maxAge} ago, and reads it again
     * otherwise. Calls that arrive while a read is under way share it. Use this for a {@code ::store}
     * command, so many players typing it at once make one request.
     *
     * @param maxAge how old a catalog may be, such as one minute
     * @return the catalog
     * @throws EdoviaException if the call failed
     * @throws IllegalStateException if this client has no server API key
     */
    public StoreCatalog catalog(Duration maxAge) {
        return EdoviaClient.await(catalogAsync(maxAge));
    }

    /**
     * Async form of {@link #catalog(Duration)}.
     *
     * @param maxAge how old a catalog may be
     * @return a future with the catalog
     * @throws IllegalStateException if this client has no server API key
     */
    public CompletableFuture<StoreCatalog> catalogAsync(Duration maxAge) {
        Objects.requireNonNull(maxAge, "maxAge");
        if (maxAge.isNegative()) {
            throw new IllegalArgumentException("maxAge can't be negative");
        }
        client.requireKey();
        StoreCatalog cached = last;
        if (cached != null && cached.fetchedAt().plus(maxAge).isAfter(Instant.now())) {
            return client.callback(CompletableFuture.completedFuture(cached));
        }
        CompletableFuture<StoreCatalog> read;
        synchronized (lock) {
            if (inFlight == null || inFlight.isDone()) {
                inFlight = fetch();
            }
            read = inFlight;
        }
        return client.callback(read);
    }

    /**
     * Returns the catalog read last, without calling Edovia.
     *
     * @return the last catalog, or empty if none was read yet
     */
    public Optional<StoreCatalog> lastCatalog() {
        return Optional.ofNullable(last);
    }

    private CompletableFuture<StoreCatalog> fetch() {
        return client.transport().request("GET", "/store", null, true)
                .thenApply(data -> {
                    StoreCatalog catalog = toCatalog(EdoviaClient.asMap(data));
                    last = catalog;
                    return catalog;
                });
    }

    static StoreCatalog toCatalog(Map<?, ?> data) {
        List<StoreCategory> categories = new ArrayList<>();
        for (Map<?, ?> row : Votes.list(data.get("categories"))) {
            categories.add(new StoreCategory(
                    EdoviaClient.string(row, "id"),
                    EdoviaClient.string(row, "slug"),
                    EdoviaClient.string(row, "name"),
                    EdoviaClient.string(row, "url")));
        }
        List<StoreProduct> products = new ArrayList<>();
        for (Map<?, ?> row : Votes.list(data.get("products"))) {
            List<DeliveryItem> items = new ArrayList<>();
            for (Map<?, ?> item : Votes.list(row.get("items"))) {
                items.add(new DeliveryItem(EdoviaClient.string(item, "id"), EdoviaClient.intOr(item, "amount", 0)));
            }
            StoreProduct.Sale sale = null;
            if (row.get("sale") instanceof Map) {
                Map<?, ?> s = (Map<?, ?>) row.get("sale");
                sale = new StoreProduct.Sale(
                        EdoviaClient.string(s, "name"),
                        EdoviaClient.string(s, "label"),
                        Purchases.toMoney(s.get("price")),
                        EdoviaClient.instant(s, "ends_at"));
            }
            products.add(new StoreProduct(
                    EdoviaClient.string(row, "id"),
                    EdoviaClient.string(row, "slug"),
                    EdoviaClient.string(row, "name"),
                    EdoviaClient.string(row, "description"),
                    EdoviaClient.string(row, "category_id"),
                    Purchases.toMoney(row.get("price")),
                    sale,
                    Boolean.TRUE.equals(row.get("featured")),
                    EdoviaClient.intOr(row, "max_quantity", 1),
                    items,
                    EdoviaClient.string(row, "image_url"),
                    EdoviaClient.string(row, "url")));
        }
        String currency = EdoviaClient.string(data, "currency");
        return new StoreCatalog(
                Boolean.TRUE.equals(data.get("open")),
                Boolean.TRUE.equals(data.get("can_buy")),
                currency == null ? "USD" : currency,
                EdoviaClient.string(data, "notice"),
                EdoviaClient.string(data, "store_url"),
                categories,
                products,
                Instant.now());
    }
}
