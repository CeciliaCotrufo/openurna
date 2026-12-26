package it.poliba.openurna.core.bulletin.payload;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Partial decryption of the total of one option, computed by one scrutineer node.
 *
 * @param partialValue   C1^x mod p, where C1 is the product of the c1 of all the ballots
 *                       and x is the secret share of the node
 * @param proofChallenge Chaum-Pedersen proof that the node used its own share
 * @param proofResponse  second part of the proof
 */
public record DecryptionShare(
        String optionId,
        @JsonSerialize(using = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(using = BulletinJson.ElementDeserializer.class)
        BigInteger partialValue,
        BigInteger proofChallenge,
        BigInteger proofResponse) {

    public DecryptionShare {
        Objects.requireNonNull(optionId, "optionId");
        Objects.requireNonNull(partialValue, "partialValue");
        Objects.requireNonNull(proofChallenge, "proofChallenge");
        Objects.requireNonNull(proofResponse, "proofResponse");
    }
}