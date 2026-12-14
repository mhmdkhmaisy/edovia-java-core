package com.edovia.core;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * An error response from the Edovia API.
 *
 * <p>Every API error has an HTTP {@link #statusCode() status}, a stable {@link #errorCode() error code}
 * that is safe to branch on, and a human-readable message. Validation errors also carry
 * {@link #details() details} per field.
 *
 * <p>Common subclasses: {@link EdoviaAuthException} (bad key or missing ability) and
 * {@link EdoviaRateLimitException} (too many requests).
 */
public class EdoviaApiException extends EdoviaException {

    private static final long serialVersionUID = 1L;

    /** The request body was invalid; see {@link #details()}. */
    public static final String VALIDATION_FAILED = "validation_failed";
    /** The API key is missing, invalid, revoked or expired. */
    public static final String UNAUTHENTICATED = "unauthenticated";
    /** The API key lacks the ability this endpoint needs. */
    public static final String FORBIDDEN = "forbidden";
    /** The server or resource doesn't exist. */
    public static final String NOT_FOUND = "not_found";
    /** The request clashes with the resource's current state, such as confirming a cancelled delivery. */
    public static final String CONFLICT = "conflict";
    /** The feature isn't set up on this Edovia, for example launcher manifests without a signing key. */
    public static final String UNAVAILABLE = "unavailable";
    /** Too many requests. */
    public static final String RATE_LIMITED = "rate_limited";
    /** Something went wrong on Edovia's side. */
    public static final String SERVER_ERROR = "server_error";

    /** The HTTP status code. */
    private final int statusCode;
    /** The API error code. */
    private final String errorCode;
    private final transient Map<String, List<String>> details;

    /**
     * Creates an API exception.
     *
     * @param statusCode the HTTP status code
     * @param errorCode the API error code, such as {@code validation_failed}
     * @param message the API's message
     * @param details per-field validation messages; may be empty
     */
    public EdoviaApiException(int statusCode, String errorCode, String message, Map<String, List<String>> details) {
        super(message + " (HTTP " + statusCode + ", " + errorCode + ")");
        this.statusCode = statusCode;
        this.errorCode = errorCode;
        this.details = details == null ? Collections.emptyMap() : Collections.unmodifiableMap(details);
    }

    /**
     * Returns the HTTP status code, such as 404 or 422.
     *
     * @return the status code
     */
    public int statusCode() {
        return statusCode;
    }

    /**
     * Returns the API's stable error code, such as {@link #VALIDATION_FAILED} or {@link #NOT_FOUND}.
     *
     * @return the error code
     */
    public String errorCode() {
        return errorCode;
    }

    /**
     * Returns the validation messages per field. Empty unless the error code is
     * {@link #VALIDATION_FAILED}.
     *
     * @return field name to messages; never {@code null}
     */
    public Map<String, List<String>> details() {
        return details == null ? Collections.emptyMap() : details;
    }
}