package com.edovia.core.internal;

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Ed25519Test {

    private static byte[] hex(String text) {
        byte[] out = new byte[text.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(text.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    /** RFC 8032, section 7.1, tests 1 to 3. */
    @Test
    void theRfcExamplesVerify() {
        String[][] examples = {
            {"d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a", "",
                "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"},
            {"3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c", "72",
                "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"},
            {"fc51cd8e6218a1a38da47ed00230f0580816ed13ba3303ac5deb911548908025", "af82",
                "6291d657deec24024827e69c3abe01a30ce548a284743a445e3680d7db5ac3ac18ff9b538d16f290ae67f760984dc6594a7c15e9716ed28dc027beceea1ec40a"},
        };
        for (String[] example : examples) {
            assertTrue(Ed25519.verify(hex(example[0]), hex(example[1]), hex(example[2])));
            assertFalse(Ed25519.verify(hex(example[0]), hex(example[1] + "00"), hex(example[2])));
        }
    }

    @Test
    void itAgreesWithAnotherImplementation() {
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 60; i++) {
            Ed25519PrivateKeyParameters key = new Ed25519PrivateKeyParameters(random);
            byte[] publicKey = key.generatePublicKey().getEncoded();
            byte[] message = new byte[random.nextInt(300)];
            random.nextBytes(message);
            Ed25519Signer signer = new Ed25519Signer();
            signer.init(true, key);
            signer.update(message, 0, message.length);
            byte[] signature = signer.generateSignature();
            assertTrue(Ed25519.verify(publicKey, message, signature));

            // One flipped bit anywhere, in the signature or the key, must give the same answer.
            int bit = random.nextInt(96 * 8);
            byte[] both = Arrays.copyOf(signature, 96);
            System.arraycopy(publicKey, 0, both, 64, 32);
            both[bit / 8] ^= (byte) (1 << (bit % 8));
            assertFalse(Ed25519.verify(Arrays.copyOfRange(both, 64, 96), message, Arrays.copyOf(both, 64)), "bit " + bit);
        }
    }

    @Test
    void malformedInputIsRefused() {
        byte[] key = hex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a");
        byte[] good = hex("e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b");
        byte[] none = new byte[0];
        assertFalse(Ed25519.verify(key, none, Arrays.copyOf(good, 63)));
        assertFalse(Ed25519.verify(Arrays.copyOf(key, 31), none, good));
        assertFalse(Ed25519.verify(key, none, new byte[64]));

        // s + L is the same number to the curve, but must not count as a second valid signature.
        BigInteger order = BigInteger.ONE.shiftLeft(252).add(new BigInteger("27742317777372353535851937790883648493"));
        byte[] s = new byte[32];
        for (int i = 0; i < 32; i++) {
            s[i] = good[63 - i];
        }
        byte[] bigger = new BigInteger(1, s).add(order).toByteArray();
        byte[] forged = good.clone();
        for (int i = 0; i < 32; i++) {
            forged[32 + i] = bigger[bigger.length - 1 - i];
        }
        assertEquals(32, bigger.length);
        assertFalse(Ed25519.verify(key, none, forged));

        // y = p + 1 is another way to write y = 1.
        byte[] notCanonical = new byte[32];
        Arrays.fill(notCanonical, (byte) 0xFF);
        notCanonical[0] = (byte) 0xEE;
        notCanonical[31] = 0x7F;
        assertFalse(Ed25519.verify(notCanonical, none, good));
    }
}
