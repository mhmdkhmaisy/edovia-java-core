package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.util.List;
import java.util.Objects;

/**
 * Everything a launcher shows, from {@link Launcher#info(String)}.
 */
public final class LauncherInfo {

    private final String serverId;
    private final String name;
    private final String description;
    private final String websiteUrl;
    private final ServerStatus status;
    private final LauncherBranding branding;
    private final List<LauncherClient> clients;
    private final List<NewsItem> news;

    /**
     * Makes the lists unmodifiable.
     *
     * @param serverId the server's public ID
     * @param name the server's name
     * @param description the description, or {@code null}
     * @param websiteUrl the website
     * @param status the live status
     * @param branding the look
     * @param clients the clients
     * @param news the news
     */
    public LauncherInfo(String serverId, String name, String description, String websiteUrl, ServerStatus status,
                        LauncherBranding branding, List<LauncherClient> clients, List<NewsItem> news) {
        clients = Compat.copyOf(clients);
        news = Compat.copyOf(news);
        this.serverId = serverId;
        this.name = name;
        this.description = description;
        this.websiteUrl = websiteUrl;
        this.status = status;
        this.branding = branding;
        this.clients = clients;
        this.news = news;
    }

    /**
     * Returns the server's public ID.
     *
     * @return the server's public ID
     */
    public String serverId() {
        return serverId;
    }

    /**
     * Returns the server's name.
     *
     * @return the server's name
     */
    public String name() {
        return name;
    }

    /**
     * Returns the server's description, or {@code null}.
     *
     * @return the description
     */
    public String description() {
        return description;
    }

    /**
     * Returns the server's website.
     *
     * @return the website
     */
    public String websiteUrl() {
        return websiteUrl;
    }

    /**
     * Returns the server's live status.
     *
     * @return the live status
     */
    public ServerStatus status() {
        return status;
    }

    /**
     * Returns how the launcher should look.
     *
     * @return the look
     */
    public LauncherBranding branding() {
        return branding;
    }

    /**
     * Returns the clients players can install, the default first; empty if none are published.
     *
     * @return the clients
     */
    public List<LauncherClient> clients() {
        return clients;
    }

    /**
     * Returns the latest news, newest first; empty if there is none or the server hides it.
     *
     * @return the news
     */
    public List<NewsItem> news() {
        return news;
    }

    /**
     * Returns the client to select first: the server's default, or {@code null} if there are none.
     *
     * @return the default client, or {@code null}
     */
    public LauncherClient defaultClient() {
        for (LauncherClient client : clients) {
            if (client.isDefault()) {
                return client;
            }
        }
        return clients.isEmpty() ? null : clients.get(0);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LauncherInfo)) {
            return false;
        }
        LauncherInfo other = (LauncherInfo) o;
        return Objects.equals(serverId, other.serverId)
                && Objects.equals(name, other.name)
                && Objects.equals(description, other.description)
                && Objects.equals(websiteUrl, other.websiteUrl)
                && Objects.equals(status, other.status)
                && Objects.equals(branding, other.branding)
                && Objects.equals(clients, other.clients)
                && Objects.equals(news, other.news);
    }

    @Override
    public int hashCode() {
        return Objects.hash(serverId, name, description, websiteUrl, status, branding, clients, news);
    }

    @Override
    public String toString() {
        return "LauncherInfo[serverId=" + serverId + ", name=" + name + ", description=" + description
                + ", websiteUrl=" + websiteUrl + ", status=" + status + ", branding=" + branding
                + ", clients=" + clients + ", news=" + news + "]";
    }
}
