package it.poliba.openurna.identity.token;

import java.io.IOException;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import org.bouncycastle.crypto.engines.RSABlindedEngine;
import org.bouncycastle.crypto.params.RSAKeyParameters;
import org.bouncycastle.crypto.params.RSAPrivateCrtKeyParameters;
import org.bouncycastle.crypto.util.PrivateKeyFactory;

/**
 * Server side of the RSA blind signature (RFC 9474, variant
 * {@code RSABSSA-SHA384-PSS-Deterministic}), used to issue anonymous voting
 * tokens (RF4, RNF1).
 * <p>
 * It signs a message already blinded by the browser: it cannot see the token
 * and could not recognise it later. The same message always gives the same
 * signature.
 */
public final class BlindSigner {

    /** Size of the election key. */
    public static final int KEY_BITS = 3072;

    /** Length of blinded messages and signatures, equal to the key size. */
    public static final int MESSAGE_BYTES = KEY_BITS / 8;

    private final RSAPrivateCrtKeyParameters privateKey;
    private final RSAKeyParameters publicKey;

    /**
     * @param pkcs8PrivateKey RSA private key in PKCS#8 format
     */
    public BlindSigner(byte[] pkcs8PrivateKey) {
        try {
            privateKey = (RSAPrivateCrtKeyParameters) PrivateKeyFactory.createKey(pkcs8PrivateKey);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid RSA private key", e);
        }
        if (privateKey.getModulus().bitLength() != KEY_BITS) {
            throw new IllegalArgumentException("The election key must be " + KEY_BITS + " bits long");
        }
        publicKey = new RSAKeyParameters(false, privateKey.getModulus(), privateKey.getPublicExponent());
    }

    /** Generates the key pair of a new election. */
    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(KEY_BITS);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA not available", e);
        }
    }

    /**
     * Signs a blinded message.
     *
     * @param blindedMessage message blinded by the browser, {@value #MESSAGE_BYTES} bytes
     * @return the blind signature, {@value #MESSAGE_BYTES} bytes
     * @throws IllegalArgumentException if the message has the wrong length or is not below the modulus
     */
    public byte[] sign(byte[] blindedMessage) {
        if (blindedMessage == null || blindedMessage.length != MESSAGE_BYTES) {
            throw new IllegalArgumentException("The blinded message must be " + MESSAGE_BYTES + " bytes long");
        }
        if (new BigInteger(1, blindedMessage).compareTo(privateKey.getModulus()) >= 0) {
            throw new IllegalArgumentException("The blinded message is out of range");
        }
        byte[] signature = applyKey(privateKey, blindedMessage);
        // Check required by RFC 9474: a wrong result could reveal the private key
        if (!Arrays.equals(applyKey(publicKey, signature), blindedMessage)) {
            throw new IllegalStateException("The blind signature could not be verified");
        }
        return signature;
    }

    private static byte[] applyKey(RSAKeyParameters key, byte[] input) {
        RSABlindedEngine engine = new RSABlindedEngine();
        engine.init(true, key);
        return engine.processBlock(input, 0, input.length);
    }
}
