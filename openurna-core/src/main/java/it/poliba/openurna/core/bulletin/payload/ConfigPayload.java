package it.poliba.openurna.core.bulletin.payload;

import com.fasterxml.jackson.annotation.JsonInclude;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.election.ElectionConfig;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Content of the CONFIG entry, written by the commission panel (RF1).
 *
 * @param tokenKey    public key of the voting tokens (X.509 encoding)
 * @param electionKey public key that encrypts the ballots, or null before the distributed
 *                    key generation: in that case it is not written in the JSON
 */
public record ConfigPayload(
        ElectionConfig election,
        byte[] tokenKey,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @JsonSerialize(using = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(using = BulletinJson.ElementDeserializer.class)
        BigInteger electionKey) {

    public ConfigPayload {
        Objects.requireNonNull(election, "election");
        Objects.requireNonNull(tokenKey, "tokenKey");
        if (electionKey != null && !GroupParameters.isInSubgroup(electionKey)) {
            throw new IllegalArgumentException("The election key is not an element of the group");
        }
    }
}
