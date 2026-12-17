package com.edovia.core;

/**
 * A store category, from {@link StoreCatalog#categories()}.
 *
 * @param id the category's ID
 * @param slug its short name in links
 * @param name its name
 * @param url the website store opened on this category, or {@code null} if the website has no
 *            store page
 */
public record StoreCategory(String id, String slug, String name, String url) {
}
