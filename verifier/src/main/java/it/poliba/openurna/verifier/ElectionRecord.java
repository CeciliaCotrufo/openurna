package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ResultPayload;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import tools.jackson.core.JacksonException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;

/**
 * The whole board and, already separated by type, the entries of the last election
 * configured on it.
 */
public record ElectionRecord(
        List<EntryRecord> board,
        List<Entry<ConfigPayload>> configs,
        List<Entry<PhaseChangePayload>> phaseChanges,
        List<Entry<VotePayload>> votes,
        List<Entry<IssuedCountPayload>> issuedCounts,
        List<Entry<SealPayload>> seals,
        List<Entry<PartialDecryptionPayload>> partialDecryptions,
        List<Entry<ResultPayload>> results) {

    /** Content of an entry with its position, its hash and who wrote it. */
    public record Entry<T>(long sequence, String hash, String sender, T payload) {
    }

    /** @throws VerificationStoppedException if there is no election or an entry is malformed */
    public static ElectionRecord of(List<EntryRecord> board) {
        String id = board.stream()
                .filter(record -> record.type() == EntryType.CONFIG)
                .reduce((first, second) -> second)
                .map(record -> parse(record, ConfigPayload.class).election().electionId())
                .orElseThrow(() -> new VerificationStoppedException("sulla bacheca non c'è nessuna elezione"));
        return new ElectionRecord(List.copyOf(board),
                select(board, id, EntryType.CONFIG, ConfigPayload.class, config -> config.election().electionId()),
                select(board, id, EntryType.PHASE_CHANGE, PhaseChangePayload.class, PhaseChangePayload::electionId),
                select(board, id, EntryType.VOTE, VotePayload.class, vote -> vote.ballot().electionId()),
                select(board, id, EntryType.ISSUED_COUNT, IssuedCountPayload.class, IssuedCountPayload::electionId),
                select(board, id, EntryType.SEAL, SealPayload.class, SealPayload::electionId),
                select(board, id, EntryType.PARTIAL_DECRYPTION, PartialDecryptionPayload.class,
                        PartialDecryptionPayload::electionId),
                select(board, id, EntryType.RESULT, ResultPayload.class, ResultPayload::electionId));
    }

    private static <T> List<Entry<T>> select(List<EntryRecord> board, String electionId, EntryType type,
                                             Class<T> payloadType, Function<T, String> idOf) {
        return board.stream()
                .filter(record -> record.type() == type)
                .map(record -> new Entry<>(record.sequence(), record.hash(), record.sender(),
                        parse(record, payloadType)))
                .filter(entry -> electionId.equals(idOf.apply(entry.payload())))
                .toList();
    }

    static <T> T parse(EntryRecord record, Class<T> payloadType) {
        try {
            return BulletinJson.read(record.payloadJson().getBytes(StandardCharsets.UTF_8), payloadType);
        } catch (JacksonException e) {
            throw new VerificationStoppedException(
                    "la voce %d (%s) non è leggibile".formatted(record.sequence(), record.type()));
        }
    }

    public ConfigPayload config() {
        return configs.getLast().payload();
    }

    public String electionId() {
        return config().election().electionId();
    }
}
