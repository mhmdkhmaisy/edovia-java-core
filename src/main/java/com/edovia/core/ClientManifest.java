package com.edovia.core;

import java.time.Instant;
import java.util.List;

/**
 * The files of a client's current version, from {@link Launcher#manifest(String, String, TrustedKey)}.
 * Only ever created after its Ed25519 signature checked out against a key you trust, so every
 * path, size and hash in it comes from the server owner.
 *
 * @param serverId the server's public ID
 * @param clientId the client's ID
 * @param name the client's name
 * @param version the version, such as {@code 1.2.0}
 * @param versionId the version's ID
 * @param publishedAt when it was published
 * @param mainFile the jar to start, relative to the client folder
 * @param javaArgs extra JVM options; only {@code -Xmx}, {@code -Xms} and {@code -Dkey=value}
 * @param files every file of the version
 * @param issuedAt when Edovia made this manifest
 * @param expiresAt when the download links stop working
 */
public record ClientManifest(
        String serverId,
        String clientId,
        String name,
        String version,
        String versionId,
        Instant publishedAt,
        String mainFile,
        List<String> javaArgs,
        List<ManifestFile> files,
        Instant issuedAt,
        Instant expiresAt) {

    /**
     * Makes the lists unmodifiable.
     *
     * @param serverId the server's public ID
     * @param clientId the client's ID
     * @param name the client's name
     * @param version the version
     * @param versionId the version's ID
     * @param publishedAt when it was published
     * @param mainFile the jar to start
     * @param javaArgs extra JVM options
     * @param files the files
     * @param issuedAt when it was made
     * @param expiresAt when the links expire
     */
    public ClientManifest {
        javaArgs = javaArgs == null ? List.of() : List.copyOf(javaArgs);
        files = files == null ? List.of() : List.copyOf(files);
    }

    /**
     * Returns the total size of all files.
     *
     * @return bytes
     */
    public long totalSize() {
        long total = 0;
        for (ManifestFile file : files) {
            total += file.size();
        }
        return total;
    }
}