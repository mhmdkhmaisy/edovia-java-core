package com.edovia.core;

import java.util.Objects;

/**
 * How far {@link ClientInstaller#install(ClientManifest, java.util.function.Consumer)} has got.
 */
public final class InstallProgress {

    private final long doneBytes;
    private final long totalBytes;
    private final String currentFile;
    private final boolean downloading;

    /**
     * Creates it from its values.
     *
     * @param doneBytes bytes checked or downloaded so far
     * @param totalBytes bytes of the whole version
     * @param currentFile the file being worked on, or {@code null} when finished
     * @param downloading {@code true} while downloading, {@code false} while checking files already
     *     there
     */
    public InstallProgress(long doneBytes, long totalBytes, String currentFile, boolean downloading) {
        this.doneBytes = doneBytes;
        this.totalBytes = totalBytes;
        this.currentFile = currentFile;
        this.downloading = downloading;
    }

    /**
     * Returns bytes checked or downloaded so far.
     *
     * @return bytes checked or downloaded so far
     */
    public long doneBytes() {
        return doneBytes;
    }

    /**
     * Returns bytes of the whole version.
     *
     * @return bytes of the whole version
     */
    public long totalBytes() {
        return totalBytes;
    }

    /**
     * Returns the file being worked on, or {@code null} when finished.
     *
     * @return the file being worked on
     */
    public String currentFile() {
        return currentFile;
    }

    /**
     * Returns {@code true} while downloading, {@code false} while checking files already there.
     *
     * @return {@code true} while downloading, {@code false} while checking files already there
     */
    public boolean downloading() {
        return downloading;
    }

    /**
     * Returns the progress from 0 to 1.
     *
     * @return the fraction done
     */
    public double fraction() {
        return totalBytes <= 0 ? 1.0 : Math.min(1.0, (double) doneBytes / totalBytes);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof InstallProgress)) {
            return false;
        }
        InstallProgress other = (InstallProgress) o;
        return doneBytes == other.doneBytes
                && totalBytes == other.totalBytes
                && Objects.equals(currentFile, other.currentFile)
                && downloading == other.downloading;
    }

    @Override
    public int hashCode() {
        return Objects.hash(doneBytes, totalBytes, currentFile, downloading);
    }

    @Override
    public String toString() {
        return "InstallProgress[doneBytes=" + doneBytes + ", totalBytes=" + totalBytes
                + ", currentFile=" + currentFile + ", downloading=" + downloading + "]";
    }
}
