package com.edovia.core;

/**
 * What {@link Players#sync(java.util.Collection)} changed.
 *
 * @param online players online after the sync
 * @param loggedIn players that were logged in because they were in the list
 * @param loggedOut players that were logged out because they weren't
 */
public record SyncResult(int online, int loggedIn, int loggedOut) {
}