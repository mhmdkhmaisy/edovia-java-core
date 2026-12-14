package com.edovia.core;

/**
 * How far {@link ClientInstaller#install(ClientManifest, java.util.function.Consumer)} has got.
 *
 * @param doneBytes bytes checked or downloaded so far
 * @param totalBytes bytes of the whole version
 * @param currentFile the file being worked on, or {@code null} when finished
 * @param downloading {@code true} while downloading, {@code false} while checking files already there
 */
public record InstallProgress(long doneBytes, long totalBytes, String currentFile, boolean downloading) {

    /**
     * Returns the progress from 0 to 1.
     *
     * @return the fraction done
     */
    public double fraction() {
        return totalBytes <= 0 ? 1.0 : Math.min(1.0, (double) doneBytes / totalBytes);
    }
}