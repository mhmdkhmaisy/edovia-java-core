package com.edovia.core;

import java.util.Objects;

/**
 * What {@link Players#sync(java.util.Collection)} changed.
 */
public final class SyncResult {

    private final int online;
    private final int loggedIn;
    private final int loggedOut;

    /**
     * Creates it from its values.
     *
     * @param online players online after the sync
     * @param loggedIn players that were logged in because they were in the list
     * @param loggedOut players that were logged out because they weren't
     */
    public SyncResult(int online, int loggedIn, int loggedOut) {
        this.online = online;
        this.loggedIn = loggedIn;
        this.loggedOut = loggedOut;
    }

    /**
     * Returns players online after the sync.
     *
     * @return players online after the sync
     */
    public int online() {
        return online;
    }

    /**
     * Returns players that were logged in because they were in the list.
     *
     * @return players that were logged in because they were in the list
     */
    public int loggedIn() {
        return loggedIn;
    }

    /**
     * Returns players that were logged out because they weren't.
     *
     * @return players that were logged out because they weren't
     */
    public int loggedOut() {
        return loggedOut;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SyncResult)) {
            return false;
        }
        SyncResult other = (SyncResult) o;
        return online == other.online
                && loggedIn == other.loggedIn
                && loggedOut == other.loggedOut;
    }

    @Override
    public int hashCode() {
        return Objects.hash(online, loggedIn, loggedOut);
    }

    @Override
    public String toString() {
        return "SyncResult[online=" + online + ", loggedIn=" + loggedIn + ", loggedOut=" + loggedOut + "]";
    }
}
