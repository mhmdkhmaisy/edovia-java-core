package com.edovia.core;

/**
 * A manifest or downloaded file failed a check: a bad signature, a path outside the client folder,
 * or a file whose size or SHA-256 doesn't match. Never install anything after this: the data may
 * have been tampered with on the way.
 */
public class EdoviaManifestException extends EdoviaException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what failed
     */
    public EdoviaManifestException(String message) {
        super(message);
    }
}