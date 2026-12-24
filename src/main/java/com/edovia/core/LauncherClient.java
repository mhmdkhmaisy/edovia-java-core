package com.edovia.core;

import java.time.Instant;
import java.util.Objects;

/**
 * A game client players can install, as listed in {@link LauncherInfo#clients()}.
 */
public final class LauncherClient {

    private final String id;
    private final String name;
    private final String description;
    private final boolean isDefault;
    private final String version;
    private final String versionId;
    private final String notes;
    private final Instant publishedAt;
    private final long size;

    /**
     * Creates it from its values.
     *
     * @param id the client's ID
     * @param name its name, such as {@code Main client}
     * @param description a short description, or {@code null}
     * @param isDefault whether it's the server's default client
     * @param version the current version, such as {@code 1.2.0}
     * @param versionId the current version's ID; it changes with every publish or rollback, so
     *     compare it with the installed one to know if an update is needed
     * @param notes what changed in this version, or {@code null}
     * @param publishedAt when this version was published
     * @param size the total download size in bytes
     */
    public LauncherClient(String id, String name, String description, boolean isDefault, String version,
                          String versionId, String notes, Instant publishedAt, long size) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.isDefault = isDefault;
        this.version = version;
        this.versionId = versionId;
        this.notes = notes;
        this.publishedAt = publishedAt;
        this.size = size;
    }

    /**
     * Returns the client's ID.
     *
     * @return the client's ID
     */
    public String id() {
        return id;
    }

    /**
     * Returns its name, such as {@code Main client}.
     *
     * @return its name
     */
    public String name() {
        return name;
    }

    /**
     * Returns a short description, or {@code null}.
     *
     * @return a short description
     */
    public String description() {
        return description;
    }

    /**
     * Returns whether it's the server's default client.
     *
     * @return whether it's the server's default client
     */
    public boolean isDefault() {
        return isDefault;
    }

    /**
     * Returns the current version, such as {@code 1.2.0}.
     *
     * @return the current version
     */
    public String version() {
        return version;
    }

    /**
     * Returns the current version's ID; it changes with every publish or rollback, so compare it
     * with the installed one to know if an update is needed.
     *
     * @return the current version's ID
     */
    public String versionId() {
        return versionId;
    }

    /**
     * Returns what changed in this version, or {@code null}.
     *
     * @return what changed in this version
     */
    public String notes() {
        return notes;
    }

    /**
     * Returns when this version was published.
     *
     * @return when this version was published
     */
    public Instant publishedAt() {
        return publishedAt;
    }

    /**
     * Returns the total download size in bytes.
     *
     * @return the total download size in bytes
     */
    public long size() {
        return size;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LauncherClient)) {
            return false;
        }
        LauncherClient other = (LauncherClient) o;
        return Objects.equals(id, other.id)
                && Objects.equals(name, other.name)
                && Objects.equals(description, other.description)
                && isDefault == other.isDefault
                && Objects.equals(version, other.version)
                && Objects.equals(versionId, other.versionId)
                && Objects.equals(notes, other.notes)
                && Objects.equals(publishedAt, other.publishedAt)
                && size == other.size;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, description, isDefault, version, versionId, notes, publishedAt, size);
    }

    @Override
    public String toString() {
        return "LauncherClient[id=" + id + ", name=" + name + ", description=" + description
                + ", isDefault=" + isDefault + ", version=" + version + ", versionId=" + versionId
                + ", notes=" + notes + ", publishedAt=" + publishedAt + ", size=" + size + "]";
    }
}
