package com.edovia.core;

import java.util.Objects;

/**
 * One file of a {@link ClientManifest}.
 */
public final class ManifestFile {

    private final String path;
    private final long size;
    private final String sha256;
    private final String url;

    /**
     * Creates it from its values.
     *
     * @param path where it goes, relative to the client folder, with forward slashes; already
     *     checked to stay inside the folder
     * @param size its size in bytes
     * @param sha256 its SHA-256 as lowercase hex
     * @param url a time-limited download link
     */
    public ManifestFile(String path, long size, String sha256, String url) {
        this.path = path;
        this.size = size;
        this.sha256 = sha256;
        this.url = url;
    }

    /**
     * Returns where it goes, relative to the client folder, with forward slashes; already checked
     * to stay inside the folder.
     *
     * @return where it goes, relative to the client folder
     */
    public String path() {
        return path;
    }

    /**
     * Returns its size in bytes.
     *
     * @return its size in bytes
     */
    public long size() {
        return size;
    }

    /**
     * Returns its SHA-256 as lowercase hex.
     *
     * @return its SHA-256 as lowercase hex
     */
    public String sha256() {
        return sha256;
    }

    /**
     * Returns a time-limited download link.
     *
     * @return a time-limited download link
     */
    public String url() {
        return url;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ManifestFile)) {
            return false;
        }
        ManifestFile other = (ManifestFile) o;
        return Objects.equals(path, other.path)
                && size == other.size
                && Objects.equals(sha256, other.sha256)
                && Objects.equals(url, other.url);
    }

    @Override
    public int hashCode() {
        return Objects.hash(path, size, sha256, url);
    }

    @Override
    public String toString() {
        return "ManifestFile[path=" + path + ", size=" + size + ", sha256=" + sha256 + ", url=" + url + "]";
    }
}
