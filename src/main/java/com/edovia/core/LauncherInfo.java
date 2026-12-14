package com.edovia.core;

import java.util.List;

/**
 * Everything a launcher shows, from {@link Launcher#info(String)}.
 *
 * @param serverId the server's public ID
 * @param name the server's name
 * @param description the server's description, or {@code null}
 * @param websiteUrl the server's website
 * @param status the server's live status
 * @param branding how the launcher should look
 * @param clients the clients players can install, the default first; empty if none are published
 * @param news the latest news, newest first; empty if there is none or the server hides it
 */
public record LauncherInfo(
        String serverId,
        String name,
        String description,
        String websiteUrl,
        ServerStatus status,
        LauncherBranding branding,
        List<LauncherClient> clients,
        List<NewsItem> news) {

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
    public LauncherInfo {
        clients = clients == null ? List.of() : List.copyOf(clients);
        news = news == null ? List.of() : List.copyOf(news);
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
}