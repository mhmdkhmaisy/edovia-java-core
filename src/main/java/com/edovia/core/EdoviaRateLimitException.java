package com.edovia.core;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Too many requests (HTTP 429). The client already waits and retries short limits by itself, so
 * this is only thrown when retries ran out or the wait was too long.
 */
public class EdoviaRateLimitException extends EdoviaApiException {

    private static final long serialVersionUID = 1L;

    /** How long to wait before trying again. */
    private final Duration retryAfter;

    /**
     * Creates a rate-limit exception.
     *
     * @param errorCode the API error code
     * @param message the API's message
     * @param details extra details; usually empty
     * @param retryAfter how long to wait before trying again
     */
    public EdoviaRateLimitException(String errorCode, String message, Map<String, List<String>> details, Duration retryAfter) {
        super(429, errorCode, message, details);
        this.retryAfter = retryAfter;
    }

    /**
     * Returns how long to wait before trying again, from the {@code Retry-After} header.
     *
     * @return the wait; {@link Duration#ZERO} if the API didn't say
     */
    public Duration retryAfter() {
        return retryAfter;
    }
}