package com.edovia.core;

/**
 * A server on Edovia.
 *
 * @param id the public ID (a ULID), shown on the server's API keys page; safe to share
 * @param name the display name
 * @param slug the permanent URL name, such as {@code aragon}
 * @param description the description, or {@code null}
 * @param game a display key such as {@code rsps}, or {@code null}; informational only
 * @param websiteUrl the server's Edovia website
 * @param status the live status
 */
public record Server(
        String id,
        String name,
        String slug,
        String description,
        String game,
        String websiteUrl,
        ServerStatus status) {
}