package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.BulletinEntry;
import it.poliba.openurna.core.bulletin.EntryReader;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;

import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * No entry was changed, removed or moved (RNF2, RF9). {@link EntryReader} checks one entry at a
 * time; here every entry must also have the next number and the hash of the entry before it,
 * from the first one of the board, and a sender that can write that type.
 */
public final class ChainCheck implements VerificationCheck {

    private final Consumer<EntryRecord> reader;

    private ChainCheck(Consumer<EntryRecord> reader) {
        this.reader = reader;
    }

    /** Checks also the signatures of the board and of the senders. */
    public static ChainCheck withSignatures(SigningKeys keys) {
        return new ChainCheck(entry -> EntryReader.read(entry, keys.boardKey(), keys));
    }

    /** Only for the local tests without certificates: see {@link SkippedSignatures}. */
    public static ChainCheck withoutSignatures() {
        return new ChainCheck(EntryReader::readWithoutSignatures);
    }

    @Override
    public String name() {
        return "Catena della bacheca";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        String previousHash = BulletinEntry.GENESIS_HASH;
        long expected = 0;
        for (EntryRecord entry : election.board()) {
            if (entry.sequence() != expected || !previousHash.equals(entry.previousHash())) {
                return CheckResult.failed("la catena si interrompe alla voce " + expected);
            }
            if (!canWrite(entry.sender(), entry.type())) {
                return CheckResult.failed("la voce %d (%s) è stata scritta da %s, che non può farlo"
                        .formatted(expected, entry.type(), entry.sender()));
            }
            try {
                reader.accept(entry);
            } catch (IllegalStateException | IllegalArgumentException e) {
                return CheckResult.failed("la voce " + expected + " è stata modificata o ha una firma sbagliata");
            }
            previousHash = entry.hash();
            expected++;
        }
        return CheckResult.passed(expected + " voci, nessuna modificata o mancante");
    }

    private static boolean canWrite(String sender, EntryType type) {
        String allowed = switch (type) {
            case CONFIG, PHASE_CHANGE, RESULT -> "commission-panel";
            case VOTE, SEAL -> "ballot-box-\\d+";
            case ISSUED_COUNT -> "identity-server";
            case PARTIAL_DECRYPTION -> "scrutineer-\\d+";
        };
        return Pattern.matches(allowed, sender);
    }
}
