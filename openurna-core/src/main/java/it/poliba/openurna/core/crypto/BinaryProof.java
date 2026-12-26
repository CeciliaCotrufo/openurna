package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Non-interactive disjunctive Chaum-Pedersen proof that a ciphertext encrypts 0 or 1,
 * without revealing which. Only challenges and responses are stored: the commitments
 * are recomputed by the verifier.
 */
public record BinaryProof(BigInteger challenge0, BigInteger challenge1, BigInteger response0, BigInteger response1) {
    public static final int BYTES = 4 * GroupParameters.EXPONENT_BYTES;

    public BinaryProof{
        for(BigInteger value : new BigInteger[] {challenge0, challenge1, response0, response1}){
            Objects.requireNonNull(value, "proof value");
            if(!GroupParameters.isExponent(value)){
                throw new IllegalArgumentException("Proof values must be in [0, q)");
            }
        }
    }

    public byte[] canonicalBytes(){
        int n = GroupParameters.EXPONENT_BYTES;
        return CanonicalEncoding.concat(CanonicalEncoding.fixed(challenge0, n), CanonicalEncoding.fixed(challenge1, n), CanonicalEncoding.fixed(response0, n), CanonicalEncoding.fixed(response1, n));
    }
}
