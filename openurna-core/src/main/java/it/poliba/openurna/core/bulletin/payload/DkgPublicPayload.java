package it.poliba.openurna.core.bulletin.payload;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.math.BigInteger;
import java.util.List;

/**
 * What a scrutineer node answers to {@code GET /dkg/{electionId}/public}: only public data.
 * The numbers are written as on the bulletin board.
 */
public record DkgPublicPayload(
        String electionId,
        int threshold,
        int scrutineerIndex,
        @JsonSerialize(using = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(using = BulletinJson.ElementDeserializer.class)
        BigInteger electionKey,
        @JsonSerialize(using = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(using = BulletinJson.ElementDeserializer.class)
        BigInteger verificationKey,
        @JsonSerialize(contentUsing = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(contentUsing = BulletinJson.ElementDeserializer.class)
        List<BigInteger> commitments) {
}
