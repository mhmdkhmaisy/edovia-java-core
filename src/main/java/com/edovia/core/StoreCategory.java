package com.edovia.core;

import java.util.Objects;

/**
 * A store category, from {@link StoreCatalog#categories()}.
 */
public final class StoreCategory {

    private final String id;
    private final String slug;
    private final String name;
    private final String url;

    /**
     * Creates it from its values.
     *
     * @param id the category's ID
     * @param slug its short name in links
     * @param name its name
     * @param url the website store opened on this category, or {@code null} if the website has no
     *     store page
     */
    public StoreCategory(String id, String slug, String name, String url) {
        this.id = id;
        this.slug = slug;
        this.name = name;
        this.url = url;
    }

    /**
     * Returns the category's ID.
     *
     * @return the category's ID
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
     * Returns the website store opened on this category, or {@code null} if the website has no
     * store page.
     *
     * @return the website store opened on this category
     */
    public String url() {
        return url;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof StoreCategory)) {
            return false;
        }
        StoreCategory other = (StoreCategory) o;
        return Objects.equals(id, other.id)
                && Objects.equals(slug, other.slug)
                && Objects.equals(name, other.name)
                && Objects.equals(url, other.url);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, slug, name, url);
    }

    @Override
    public String toString() {
        return "StoreCategory[id=" + id + ", slug=" + slug + ", name=" + name + ", url=" + url + "]";
    }
}
