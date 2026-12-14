package com.edovia.core;

import java.util.List;
import java.util.Map;

/**
 * The API key was rejected (HTTP 401) or lacks the ability the call needs (HTTP 403).
 *
 * <p>Check that the key is copied correctly, hasn't been revoked or expired, and has the right
 * abilities on the server's <b>API keys</b> page. Retrying won't help.
 */
public class EdoviaAuthException extends EdoviaApiException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an auth exception.
     *
     * @param statusCode 401 or 403
     * @param errorCode the API error code
     * @param message the API's message
     * @param details extra details; usually empty
     */
    public EdoviaAuthException(int statusCode, String errorCode, String message, Map<String, List<String>> details) {
        super(statusCode, errorCode, message, details);
    }
}