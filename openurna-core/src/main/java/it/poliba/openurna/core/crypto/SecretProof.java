package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Schnorr proof that a scrutineer node knows the secret behind its first commitment. Without it
 * a node could choose its commitment after seeing the others, and control the election key.
 */
public record SecretProof(BigInteger challenge, BigInteger response) {

    public SecretProof {
        Objects.requireNonNull(challenge, "challenge");
        Objects.requireNonNull(response, "response");
        if (!GroupParameters.isExponent(challenge) || !GroupParameters.isExponent(response)) {
            throw new IllegalArgumentException("Proof values must be in [0, q)");
        }
    }
}