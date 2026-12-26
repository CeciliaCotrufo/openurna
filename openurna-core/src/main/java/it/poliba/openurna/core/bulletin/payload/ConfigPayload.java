package it.poliba.openurna.core.bulletin.payload;

import com.fasterxml.jackson.annotation.JsonInclude;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.election.ElectionConfig;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;

/**
 * Content of the CONFIG entry, written by the commission panel (RF1). The fields that
 * are null, for example without the distributed key generation, are not written in the JSON.
 *
 * @param tokenKey    public key of the voting tokens (X.509 encoding)
 * @param electionKey public key that encrypts the ballots
 * @param threshold   scrutineers needed to decrypt the totals
 * @param scrutineers public data of each scrutineer, in order of index
 * @param ballotBoxes keys that check the receipts; null in the local tests without certificates
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConfigPayload(
        ElectionConfig election,
        byte[] tokenKey,
        @JsonSerialize(using = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(using = BulletinJson.ElementDeserializer.class)
        BigInteger electionKey,
        Integer threshold,
        List<ScrutineerKey> scrutineers,
        List<BallotBoxKey> ballotBoxes) {

    public ConfigPayload {
        Objects.requireNonNull(election, "election");
        Objects.requireNonNull(tokenKey, "tokenKey");
        if (electionKey != null && !GroupParameters.isInSubgroup(electionKey)) {
            throw new IllegalArgumentException("The election key is not an element of the group");
        }
    }

    /** Configuration without the data of the scrutineers. */
    public ConfigPayload(ElectionConfig election, byte[] tokenKey, BigInteger electionKey) {
        this(election, tokenKey, electionKey, null, null, null);
    }

    /** Complete configuration, after the distributed key generation. */
    public static ConfigPayload complete(ElectionConfig election, byte[] tokenKey, ElectionKeys keys,
                                         List<BallotBoxKey> ballotBoxes) {
        return new ConfigPayload(election, tokenKey, keys.electionKey(), keys.threshold(), keys.scrutineers(),
                ballotBoxes);
    }
}
