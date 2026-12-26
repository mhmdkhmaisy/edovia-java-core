package com.edovia.core.internal;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/**
 * Checks Ed25519 signatures (RFC 8032) on Java versions that can't, which is everything before
 * Java 15. It only ever handles public data (a public key, a message and a signature), so it doesn't
 * need to hide its timing. It can't sign.
 */
public final class Ed25519 {

    /** The field prime, 2^255 - 19. */
    private static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    /** The order of the base point. */
    private static final BigInteger L = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));
    /** The curve constant, -121665/121666. */
    private static final BigInteger D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    private static final BigInteger D2 = D.shiftLeft(1).mod(P);
    private static final BigInteger SQRT_MINUS_ONE = BigInteger.valueOf(2)
            .modPow(P.subtract(BigInteger.ONE).shiftRight(2), P);
    private static final Point NEUTRAL = new Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO);
    /** The base point: y = 4/5, with an even x. */
    private static final Point BASE = decode(encodeNumber(
            BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(P)).mod(P)));

    private Ed25519() {
    }

    /**
     * Checks a signature.
     *
     * @param publicKey the raw 32-byte public key
     * @param message the signed bytes
     * @param signature the 64-byte signature
     * @return {@code true} if it's valid
     */
    public static boolean verify(byte[] publicKey, byte[] message, byte[] signature) {
        if (publicKey.length != 32 || signature.length != 64) {
            return false;
        }
        byte[] r = Arrays.copyOfRange(signature, 0, 32);
        BigInteger s = decodeNumber(Arrays.copyOfRange(signature, 32, 64));
        if (s.compareTo(L) >= 0) {
            // The same signature written another way: RFC 8032 says to refuse it.
            return false;
        }
        Point key = decode(publicKey);
        if (key == null) {
            return false;
        }
        MessageDigest sha512;
        try {
            sha512 = MessageDigest.getInstance("SHA-512");
        } catch (NoSuchAlgorithmException e) {
            return false;
        }
        sha512.update(r);
        sha512.update(publicKey);
        BigInteger k = decodeNumber(sha512.digest(message)).mod(L);
        // Valid if s*B = R + k*A, so R must be the encoding of s*B - k*A.
        Point expected = BASE.multiply(s).add(key.negate().multiply(k));
        return Arrays.equals(expected.encode(), r);
    }

    /** Reads a point, or returns {@code null} if the bytes aren't the encoding of one. */
    private static Point decode(byte[] encoded) {
        byte[] bytes = encoded.clone();
        boolean oddX = (bytes[31] & 0x80) != 0;
        bytes[31] &= 0x7F;
        BigInteger y = decodeNumber(bytes);
        if (y.compareTo(P) >= 0) {
            return null;
        }
        // x^2 = (y^2 - 1) / (d*y^2 + 1)
        BigInteger y2 = y.multiply(y).mod(P);
        BigInteger x2 = y2.subtract(BigInteger.ONE).multiply(D.multiply(y2).add(BigInteger.ONE).modInverse(P)).mod(P);
        BigInteger x = x2.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P);
        if (!x.multiply(x).mod(P).equals(x2)) {
            x = x.multiply(SQRT_MINUS_ONE).mod(P);
            if (!x.multiply(x).mod(P).equals(x2)) {
                return null;
            }
        }
        if (x.signum() == 0 && oddX) {
            return null;
        }
        if (x.testBit(0) != oddX) {
            x = P.subtract(x);
        }
        return new Point(x, y, BigInteger.ONE, x.multiply(y).mod(P));
    }

    private static BigInteger decodeNumber(byte[] littleEndian) {
        return new BigInteger(1, reverse(littleEndian));
    }

    private static byte[] encodeNumber(BigInteger value) {
        byte[] bigEndian = value.toByteArray();
        byte[] out = new byte[32];
        for (int i = 0; i < 32 && i < bigEndian.length; i++) {
            out[i] = bigEndian[bigEndian.length - 1 - i];
        }
        return out;
    }

    private static byte[] reverse(byte[] bytes) {
        byte[] out = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            out[i] = bytes[bytes.length - 1 - i];
        }
        return out;
    }

    /** A point in extended coordinates: x = X/Z, y = Y/Z, x*y = T/Z. */
    private static final class Point {

        private final BigInteger x;
        private final BigInteger y;
        private final BigInteger z;
        private final BigInteger t;

        Point(BigInteger x, BigInteger y, BigInteger z, BigInteger t) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.t = t;
        }

        /** RFC 8032, section 5.1.4. Complete: it also works for doubling and the neutral point. */
        Point add(Point other) {
            BigInteger a = y.subtract(x).multiply(other.y.subtract(other.x)).mod(P);
            BigInteger b = y.add(x).multiply(other.y.add(other.x)).mod(P);
            BigInteger c = t.multiply(D2).mod(P).multiply(other.t).mod(P);
            BigInteger d = z.multiply(other.z).shiftLeft(1).mod(P);
            BigInteger e = b.subtract(a);
            BigInteger f = d.subtract(c);
            BigInteger g = d.add(c);
            BigInteger h = b.add(a);
            return new Point(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P));
        }

        Point negate() {
            return new Point(P.subtract(x).mod(P), y, z, P.subtract(t).mod(P));
        }

        Point multiply(BigInteger factor) {
            Point result = NEUTRAL;
            for (int bit = factor.bitLength() - 1; bit >= 0; bit--) {
                result = result.add(result);
                if (factor.testBit(bit)) {
                    result = result.add(this);
                }
            }
            return result;
        }

        byte[] encode() {
            BigInteger inverse = z.modInverse(P);
            byte[] out = encodeNumber(y.multiply(inverse).mod(P));
            if (x.multiply(inverse).mod(P).testBit(0)) {
                out[31] |= (byte) 0x80;
            }
            return out;
        }
    }
}
