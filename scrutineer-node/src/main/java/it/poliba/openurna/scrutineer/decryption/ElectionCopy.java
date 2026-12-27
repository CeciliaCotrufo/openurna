package it.poliba.openurna.scrutineer.decryption;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.election.ElectionPhase;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * One election in the local copy of the board. The board contains the elections one after the
 * other: each one starts from its CONFIG entry.
 *
 * @param entries from CONFIG to the last entry of the election
 */
record ElectionCopy(ConfigPayload config, List<EntryRecord> entries) {

    /** The last election of the board; empty if there is none. */
    static Optional<ElectionCopy> last(List<EntryRecord> board) {
        for (int i = board.size() - 1; i >= 0; i--) {
            if (board.get(i).type() == EntryType.CONFIG) {
                return Optional.of(new ElectionCopy(read(board.get(i), ConfigPayload.class),
                        board.subList(i, board.size())));
            }
        }
        return Optional.empty();
    }

    /** Only the last election can be decrypted: the previous ones are already finished. */
    static Optional<ElectionCopy> of(String electionId, List<EntryRecord> board) {
        return last(board).filter(election -> election.electionId().equals(electionId));
    }

    String electionId() {
        return config.election().electionId();
    }

    ElectionPhase phase() {
        return ofType(EntryType.PHASE_CHANGE)
                .reduce((first, second) -> second)
                .map(entry -> read(entry, PhaseChangePayload.class).phase())
                .orElse(ElectionPhase.CONFIGURING);
    }

    Optional<EntryRecord> seal() {
        return ofType(EntryType.SEAL).findFirst();
    }

    /** All the votes: the board does not accept others after the seal. */
    List<VotePayload> votes() {
        return ofType(EntryType.VOTE).map(entry -> read(entry, VotePayload.class)).toList();
    }

    boolean hasDecryptionOf(String scrutineer) {
        return ofType(EntryType.PARTIAL_DECRYPTION).anyMatch(entry -> entry.sender().equals(scrutineer));
    }

    static <T> T read(EntryRecord entry, Class<T> type) {
        return BulletinJson.read(entry.payloadJson().getBytes(StandardCharsets.UTF_8), type);
    }

    private Stream<EntryRecord> ofType(EntryType type) {
        return entries.stream().filter(entry -> entry.type() == type);
    }
}
