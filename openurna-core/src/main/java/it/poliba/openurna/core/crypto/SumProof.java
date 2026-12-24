package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Non-interactive Chaum-Pedersen proof that the product of all selection ciphertexts
 * encrypts exactly 1, i.e. the voter made exactly one choice (BLANK included).
 */
public record SumProof(BigInteger challenge, BigInteger response) {
    public static final int BYTES = 2 * GroupParameters.EXPONENT_BYTES;

    public SumProof{
        Objects.requireNonNull(challenge, "challenge");
        Objects.requireNonNull(response, "response");
        if(!GroupParameters.isExponent(challenge) || !GroupParameters.isExponent(response)){
            throw new IllegalArgumentException("Proof values must be in [0, p)");
        }
    }

    public byte[] canonicalBytes(){
        int n = GroupParameters.EXPONENT_BYTES;
        return CanonicalEncoding.concat(CanonicalEncoding.fixed(challenge, n), CanonicalEncoding.fixed(response, n));
    }
}
