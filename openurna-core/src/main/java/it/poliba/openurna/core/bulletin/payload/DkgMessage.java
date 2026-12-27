package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.crypto.SecretProof;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;

/**
 * Message that a scrutineer node sends to another one during the distributed key generation.
 * It never goes on the bulletin board: the share is secret and different for every receiver.
 *
 * @param attemptId       attempt started by the panel: a message of an old one is not accepted
 * @param scrutineerIndex node that sends the message
 * @param commitments     commitments to its polynomial, the constant term first
 * @param proof           proof that the sender knows its own secret
 * @param share           value of its polynomial for the node that receives the message
 */
public record DkgMessage(
        String electionId,
        String attemptId,
        int scrutineerIndex,
        @JsonSerialize(contentUsing = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(contentUsing = BulletinJson.ElementDeserializer.class)
        List<BigInteger> commitments,
        SecretProof proof,
        BigInteger share) {

    public DkgMessage {
        Objects.requireNonNull(electionId, "electionId");
        Objects.requireNonNull(attemptId, "attemptId");
        Objects.requireNonNull(proof, "proof");
        Objects.requireNonNull(share, "share");
        commitments = List.copyOf(commitments);
    }

    /** The share must not end up in the logs. */
    @Override
    public String toString() {
        return "DkgMessage[attempt " + attemptId + ", from scrutineer " + scrutineerIndex + "]";
    }
}