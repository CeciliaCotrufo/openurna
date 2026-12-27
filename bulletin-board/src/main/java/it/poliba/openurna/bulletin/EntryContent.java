package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ResultPayload;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;

/**
 * Content of an entry, read from its JSON, with the data the board needs to check it.
 *
 * @param tokenId     only for votes, otherwise null
 * @param receiptHash only for votes, otherwise null
 */
record EntryContent(Object payload, String electionId, String tokenId, String receiptHash) {

    /** @throws InvalidEntryException if the JSON is not the one expected for this type */
    static EntryContent read(EntryType type, byte[] json) {
        try {
            return switch (type) {
                case CONFIG -> {
                    ConfigPayload config = BulletinJson.read(json, ConfigPayload.class);
                    yield of(config, config.election().electionId());
                }
                case PHASE_CHANGE -> {
                    PhaseChangePayload change = BulletinJson.read(json, PhaseChangePayload.class);
                    yield of(change, change.electionId());
                }
                case VOTE -> {
                    VotePayload vote = BulletinJson.read(json, VotePayload.class);
                    yield new EntryContent(vote, vote.ballot().electionId(), vote.token().id(),
                            vote.ballot().receiptHash());
                }
                case ISSUED_COUNT -> {
                    IssuedCountPayload issued = BulletinJson.read(json, IssuedCountPayload.class);
                    yield of(issued, issued.electionId());
                }
                case SEAL -> {
                    SealPayload seal = BulletinJson.read(json, SealPayload.class);
                    yield of(seal, seal.electionId());
                }
                case PARTIAL_DECRYPTION -> {
                    PartialDecryptionPayload partial = BulletinJson.read(json, PartialDecryptionPayload.class);
                    yield of(partial, partial.electionId());
                }
                case RESULT -> {
                    ResultPayload result = BulletinJson.read(json, ResultPayload.class);
                    yield of(result, result.electionId());
                }
            };
        } catch (RuntimeException e) {
            throw new InvalidEntryException("Invalid content for " + type, e);
        }
    }

    private static EntryContent of(Object payload, String electionId) {
        return new EntryContent(payload, electionId, null, null);
    }
}