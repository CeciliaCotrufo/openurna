package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Exponential ElGamal ciphertext: c1 = g^r mod p, c2 = g^m * h^r mod p.
 * The constructor checks only the range; subgroup membership is checked by validators.
 */

public record ElGamalCiphertext(BigInteger c1, BigInteger c2) {
    public static final int BYTES = 2 * GroupParameters.ELEMENT_BYTES;

    public ElGamalCiphertext{
        Objects.requireNonNull(c1, "c1");
        Objects.requireNonNull(c2, "c2");
        if(!GroupParameters.isElementInRange(c1) || !GroupParameters.isElementInRange(c2)){
            throw new IllegalArgumentException("Ciphertext components must be in [1, p)");
        }
    }

    public boolean isInSubgroup(){
        return GroupParameters.isInSubgroup(c1) && GroupParameters.isInSubgroup(c2);
    }

    public byte[] canonicalBytes(){
        return CanonicalEncoding.concat(CanonicalEncoding.fixed(c1, GroupParameters.ELEMENT_BYTES), CanonicalEncoding.fixed(c2, GroupParameters.ELEMENT_BYTES));
    }
}
