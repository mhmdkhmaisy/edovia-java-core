package com.edovia.core;

import java.time.Instant;
import java.util.Objects;

/**
 * A news post from the server's website.
 */
public final class NewsItem {

    private final String title;
    private final String summary;
    private final String url;
    private final boolean pinned;
    private final Instant publishedAt;

    /**
     * Creates it from its values.
     *
     * @param title the title
     * @param summary a short plain-text summary
     * @param url the post on the website
     * @param pinned whether the server pinned it
     * @param publishedAt when it was published
     */
    public NewsItem(String title, String summary, String url, boolean pinned, Instant publishedAt) {
        this.title = title;
        this.summary = summary;
        this.url = url;
        this.pinned = pinned;
        this.publishedAt = publishedAt;
    }

    /**
     * Returns the title.
     *
     * @return the title
     */
    public String title() {
        return title;
    }

    /**
     * Returns a short plain-text summary.
     *
     * @return a short plain-text summary
     */
    public String summary() {
        return summary;
    }

    /**
     * Returns the post on the website.
     *
     * @return the post on the website
     */
    public String url() {
        return url;
    }

    /**
     * Returns whether the server pinned it.
     *
     * @return whether the server pinned it
     */
    public boolean pinned() {
        return pinned;
    }

    /**
     * Returns when it was published.
     *
     * @return when it was published
     */
    public Instant publishedAt() {
        return publishedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof NewsItem)) {
            return false;
        }
        NewsItem other = (NewsItem) o;
        return Objects.equals(title, other.title)
                && Objects.equals(summary, other.summary)
                && Objects.equals(url, other.url)
                && pinned == other.pinned
                && Objects.equals(publishedAt, other.publishedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(title, summary, url, pinned, publishedAt);
    }

    @Override
    public String toString() {
        return "NewsItem[title=" + title + ", summary=" + summary + ", url=" + url + ", pinned=" + pinned
                + ", publishedAt=" + publishedAt + "]";
    }
}
