package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.security.SecureRandom;

import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/** Secret random numbers for encryption, proofs and keys. */
public final class RandomExponent {

    private static final SecureRandom RANDOM = new SecureRandom();

    private RandomExponent() {
    }

    /** Uniform value in [1, q). */
    public static BigInteger next() {
        BigInteger value;
        do {
            value = new BigInteger(Q.bitLength(), RANDOM);
        } while (value.signum() == 0 || value.compareTo(Q) >= 0);
        return value;
    }
}