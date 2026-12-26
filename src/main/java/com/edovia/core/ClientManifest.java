package com.edovia.core;

import com.edovia.core.internal.Compat;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * The files of a client's current version, from {@link Launcher#manifest(String, String, TrustedKey)}.
 * Only ever created after its Ed25519 signature checked out against a key you trust, so every
 * path, size and hash in it comes from the server owner.
 */
public final class ClientManifest {

    private final String serverId;
    private final String clientId;
    private final String name;
    private final String version;
    private final String versionId;
    private final Instant publishedAt;
    private final String mainFile;
    private final List<String> javaArgs;
    private final List<ManifestFile> files;
    private final Instant issuedAt;
    private final Instant expiresAt;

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
    public ClientManifest(String serverId, String clientId, String name, String version, String versionId,
                          Instant publishedAt, String mainFile, List<String> javaArgs, List<ManifestFile> files,
                          Instant issuedAt, Instant expiresAt) {
        javaArgs = Compat.copyOf(javaArgs);
        files = Compat.copyOf(files);
        this.serverId = serverId;
        this.clientId = clientId;
        this.name = name;
        this.version = version;
        this.versionId = versionId;
        this.publishedAt = publishedAt;
        this.mainFile = mainFile;
        this.javaArgs = javaArgs;
        this.files = files;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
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
     * Returns the client's ID.
     *
     * @return the client's ID
     */
    public String clientId() {
        return clientId;
    }

    /**
     * Returns the client's name.
     *
     * @return the client's name
     */
    public String name() {
        return name;
    }

    /**
     * Returns the version, such as {@code 1.2.0}.
     *
     * @return the version
     */
    public String version() {
        return version;
    }

    /**
     * Returns the version's ID.
     *
     * @return the version's ID
     */
    public String versionId() {
        return versionId;
    }

    /**
     * Returns when it was published.
     *
     * @return when it was published
     */
    public Instant publishedAt() {
        return publishedAt;
    }

    /**
     * Returns the jar to start, relative to the client folder.
     *
     * @return the jar to start
     */
    public String mainFile() {
        return mainFile;
    }

    /**
     * Returns extra JVM options; only {@code -Xmx}, {@code -Xms} and {@code -Dkey=value}.
     *
     * @return extra JVM options
     */
    public List<String> javaArgs() {
        return javaArgs;
    }

    /**
     * Returns every file of the version.
     *
     * @return the files
     */
    public List<ManifestFile> files() {
        return files;
    }

    /**
     * Returns when Edovia made this manifest.
     *
     * @return when it was made
     */
    public Instant issuedAt() {
        return issuedAt;
    }

    /**
     * Returns when the download links stop working.
     *
     * @return when the links expire
     */
    public Instant expiresAt() {
        return expiresAt;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ClientManifest)) {
            return false;
        }
        ClientManifest other = (ClientManifest) o;
        return Objects.equals(serverId, other.serverId)
                && Objects.equals(clientId, other.clientId)
                && Objects.equals(name, other.name)
                && Objects.equals(version, other.version)
                && Objects.equals(versionId, other.versionId)
                && Objects.equals(publishedAt, other.publishedAt)
                && Objects.equals(mainFile, other.mainFile)
                && Objects.equals(javaArgs, other.javaArgs)
                && Objects.equals(files, other.files)
                && Objects.equals(issuedAt, other.issuedAt)
                && Objects.equals(expiresAt, other.expiresAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(serverId, clientId, name, version, versionId, publishedAt, mainFile, javaArgs, files, issuedAt, expiresAt);
    }

    @Override
    public String toString() {
        return "ClientManifest[serverId=" + serverId + ", clientId=" + clientId + ", name=" + name
                + ", version=" + version + ", versionId=" + versionId + ", publishedAt=" + publishedAt
                + ", mainFile=" + mainFile + ", javaArgs=" + javaArgs + ", files=" + files
                + ", issuedAt=" + issuedAt + ", expiresAt=" + expiresAt + "]";
    }
}
