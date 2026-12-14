package com.edovia.core;

/**
 * What {@link ClientInstaller#install(ClientManifest, java.util.function.Consumer)} did.
 *
 * @param downloaded files downloaded because they were missing or different
 * @param unchanged files already there and correct
 * @param removed files from the previous version that aren't in this one, deleted
 * @param downloadedBytes bytes downloaded
 */
public record InstallResult(int downloaded, int unchanged, int removed, long downloadedBytes) {
}