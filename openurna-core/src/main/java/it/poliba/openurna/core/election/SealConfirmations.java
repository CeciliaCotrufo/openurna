package it.poliba.openurna.core.election;

/**
 * Answers of the scrutineer nodes about the final hash of the bulletin board.
 *
 * @param required    threshold t of nodes that must confirm the hash
 * @param matching    nodes that confirmed the same hash
 * @param conflicting nodes that reported a different hash
 */
public record SealConfirmations(int required, int matching, int conflicting) {

    public SealConfirmations {
        if (required < 1 || matching < 0 || conflicting < 0) {
            throw new IllegalArgumentException("Invalid number of confirmations");
        }
    }

    /** At least t nodes agree and none disagrees; unreachable nodes do not block the tally (RNF5). */
    public boolean allowTally() {
        return matching >= required && conflicting == 0;
    }
}
