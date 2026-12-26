package com.edovia.core;

import java.util.Objects;

/**
 * A server on Edovia.
 */
public final class Server {

    private final String id;
    private final String name;
    private final String slug;
    private final String description;
    private final String game;
    private final String websiteUrl;
    private final ServerStatus status;

    /**
     * Creates it from its values.
     *
     * @param id the public ID (a ULID), shown on the server's API keys page; safe to share
     * @param name the display name
     * @param slug the permanent URL name, such as {@code aragon}
     * @param description the description, or {@code null}
     * @param game a display key such as {@code rsps}, or {@code null}; informational only
     * @param websiteUrl the server's Edovia website
     * @param status the live status
     */
    public Server(String id, String name, String slug, String description, String game, String websiteUrl,
                  ServerStatus status) {
        this.id = id;
        this.name = name;
        this.slug = slug;
        this.description = description;
        this.game = game;
        this.websiteUrl = websiteUrl;
        this.status = status;
    }

    /**
     * Returns the public ID (a ULID), shown on the server's API keys page; safe to share.
     *
     * @return the public ID (a ULID), shown on the server's API keys page
     */
    public String id() {
        return id;
    }

    /**
     * Returns the display name.
     *
     * @return the display name
     */
    public String name() {
        return name;
    }

    /**
     * Returns the permanent URL name, such as {@code aragon}.
     *
     * @return the permanent URL name
     */
    public String slug() {
        return slug;
    }

    /**
     * Returns the description, or {@code null}.
     *
     * @return the description
     */
    public String description() {
        return description;
    }

    /**
     * Returns a display key such as {@code rsps}, or {@code null}; informational only.
     *
     * @return a display key such as {@code rsps}
     */
    public String game() {
        return game;
    }

    /**
     * Returns the server's Edovia website.
     *
     * @return the server's Edovia website
     */
    public String websiteUrl() {
        return websiteUrl;
    }

    /**
     * Returns the live status.
     *
     * @return the live status
     */
    public ServerStatus status() {
        return status;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Server)) {
            return false;
        }
        Server other = (Server) o;
        return Objects.equals(id, other.id)
                && Objects.equals(name, other.name)
                && Objects.equals(slug, other.slug)
                && Objects.equals(description, other.description)
                && Objects.equals(game, other.game)
                && Objects.equals(websiteUrl, other.websiteUrl)
                && Objects.equals(status, other.status);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, slug, description, game, websiteUrl, status);
    }

    @Override
    public String toString() {
        return "Server[id=" + id + ", name=" + name + ", slug=" + slug + ", description=" + description
                + ", game=" + game + ", websiteUrl=" + websiteUrl + ", status=" + status + "]";
    }
}
