package com.edovia.core;

import com.edovia.core.internal.Ed25519;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * The Ed25519 public key a launcher trusts to sign manifests. Build it into the launcher: never
 * fetch it from the network, or anyone who can change the network can change what gets installed.
 *
 * <pre>{@code
 * TrustedKey key = TrustedKey.of("q83vEjRWeJq83vEjRWeJq83vEjRWeJq83vEjRWeJq80=");
 * }</pre>
 */
public final class TrustedKey {

    // ASN.1 prefix that turns a raw 32-byte Ed25519 key into X.509 SubjectPublicKeyInfo.
    private static final byte[] X509_PREFIX = {0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00};

    /** {@code null} when this Java has no Ed25519 of its own, which came in Java 15. */
    private final PublicKey key;
    private final byte[] raw;
    private final String encoded;

    private TrustedKey(PublicKey key, byte[] raw, String encoded) {
        this.key = key;
        this.raw = raw;
        this.encoded = encoded;
    }

    /**
     * Reads a key as Edovia prints it: base64 of the raw 32 bytes.
     *
     * @param base64 the public key
     * @return the key
     * @throws IllegalArgumentException if it isn't a 32-byte Ed25519 key
     */
    public static TrustedKey of(String base64) {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64 == null ? "" : base64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The trusted key isn't valid base64", e);
        }
        if (raw.length != 32) {
            throw new IllegalArgumentException("An Ed25519 public key is 32 bytes");
        }
        byte[] spki = new byte[X509_PREFIX.length + raw.length];
        System.arraycopy(X509_PREFIX, 0, spki, 0, X509_PREFIX.length);
        System.arraycopy(raw, 0, spki, X509_PREFIX.length, raw.length);
        try {
            return new TrustedKey(KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(spki)), raw, base64.trim());
        } catch (NoSuchAlgorithmException e) {
            return new TrustedKey(null, raw, base64.trim());
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Couldn't read the trusted key", e);
        }
    }

    /**
     * Checks an Ed25519 signature.
     *
     * @param message the signed bytes
     * @param signature the signature
     * @return {@code true} if it's valid for this key
     */
    public boolean verifies(byte[] message, byte[] signature) {
        if (key == null) {
            return Ed25519.verify(raw, message, signature);
        }
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(key);
            verifier.update(message);
            return verifier.verify(signature);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Returns the key as base64, as passed to {@link #of(String)}.
     *
     * @return the key
     */
    @Override
    public String toString() {
        return encoded;
    }
}