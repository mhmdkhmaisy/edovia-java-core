package com.edovia.core;

import java.time.Instant;

/**
 * A game client players can install, as listed in {@link LauncherInfo#clients()}.
 *
 * @param id the client's ID
 * @param name its name, such as {@code Main client}
 * @param description a short description, or {@code null}
 * @param isDefault whether it's the server's default client
 * @param version the current version, such as {@code 1.2.0}
 * @param versionId the current version's ID; it changes with every publish or rollback, so compare
 *     it with the installed one to know if an update is needed
 * @param notes what changed in this version, or {@code null}
 * @param publishedAt when this version was published
 * @param size the total download size in bytes
 */
public record LauncherClient(
        String id,
        String name,
        String description,
        boolean isDefault,
        String version,
        String versionId,
        String notes,
        Instant publishedAt,
        long size) {
}