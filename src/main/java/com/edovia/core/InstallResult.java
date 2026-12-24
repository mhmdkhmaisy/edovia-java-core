package com.edovia.core;

import java.util.Objects;

/**
 * What {@link ClientInstaller#install(ClientManifest, java.util.function.Consumer)} did.
 */
public final class InstallResult {

    private final int downloaded;
    private final int unchanged;
    private final int removed;
    private final long downloadedBytes;

    /**
     * Creates it from its values.
     *
     * @param downloaded files downloaded because they were missing or different
     * @param unchanged files already there and correct
     * @param removed files from the previous version that aren't in this one, deleted
     * @param downloadedBytes bytes downloaded
     */
    public InstallResult(int downloaded, int unchanged, int removed, long downloadedBytes) {
        this.downloaded = downloaded;
        this.unchanged = unchanged;
        this.removed = removed;
        this.downloadedBytes = downloadedBytes;
    }

    /**
     * Returns files downloaded because they were missing or different.
     *
     * @return files downloaded because they were missing or different
     */
    public int downloaded() {
        return downloaded;
    }

    /**
     * Returns files already there and correct.
     *
     * @return files already there and correct
     */
    public int unchanged() {
        return unchanged;
    }

    /**
     * Returns files from the previous version that aren't in this one, deleted.
     *
     * @return files from the previous version that aren't in this one, deleted
     */
    public int removed() {
        return removed;
    }

    /**
     * Returns bytes downloaded.
     *
     * @return bytes downloaded
     */
    public long downloadedBytes() {
        return downloadedBytes;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof InstallResult)) {
            return false;
        }
        InstallResult other = (InstallResult) o;
        return downloaded == other.downloaded
                && unchanged == other.unchanged
                && removed == other.removed
                && downloadedBytes == other.downloadedBytes;
    }

    @Override
    public int hashCode() {
        return Objects.hash(downloaded, unchanged, removed, downloadedBytes);
    }

    @Override
    public String toString() {
        return "InstallResult[downloaded=" + downloaded + ", unchanged=" + unchanged + ", removed=" + removed
                + ", downloadedBytes=" + downloadedBytes + "]";
    }
}
