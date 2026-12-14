package com.edovia.core;

import java.time.Instant;

/**
 * A news post from the server's website.
 *
 * @param title the title
 * @param summary a short plain-text summary
 * @param url the post on the website
 * @param pinned whether the server pinned it
 * @param publishedAt when it was published
 */
public record NewsItem(String title, String summary, String url, boolean pinned, Instant publishedAt) {
}