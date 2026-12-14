package com.edovia.core;

/**
 * The base class of every exception this library throws.
 *
 * <p>Thrown on its own when Edovia couldn't be reached at all, for example because of a timeout or a
 * network error, after the client has retried. Errors returned by the API are thrown as
 * {@link EdoviaApiException} or one of its subclasses.
 *
 * <p>Messages never contain the server API key.
 */
public class EdoviaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception.
     *
     * @param message what went wrong
     */
    public EdoviaException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a cause.
     *
     * @param message what went wrong
     * @param cause the underlying error
     */
    public EdoviaException(String message, Throwable cause) {
        super(message, cause);
    }
}