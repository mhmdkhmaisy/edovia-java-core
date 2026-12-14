package com.edovia.core;

/**
 * One file of a {@link ClientManifest}.
 *
 * @param path where it goes, relative to the client folder, with forward slashes; already checked
 *     to stay inside the folder
 * @param size its size in bytes
 * @param sha256 its SHA-256 as lowercase hex
 * @param url a time-limited download link
 */
public record ManifestFile(String path, long size, String sha256, String url) {
}