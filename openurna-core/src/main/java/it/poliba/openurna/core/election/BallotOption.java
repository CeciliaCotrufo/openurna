package it.poliba.openurna.core.election;

import java.util.regex.Pattern;

/**
 * One option on the ballot paper: a list, a list with one of its candidates,
 * or the blank ballot.
 * The {@link #id()} is the text used in the encrypted ballots, in the partial
 * decryptions and in the browser, so it must always be the same.
 *
 * @param listId      the chosen list, or {@link #BLANK_ID} for the blank ballot
 * @param candidateId the preferred candidate, or null when only the list is voted
 */
public record BallotOption(String listId, String candidateId) {

    private static final String SEPARATOR = ":";
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    public static final String BLANK_ID = "BLANK";
    // Must stay below VALID_ID, which the constructor uses
    public static final BallotOption BLANK = new BallotOption(BLANK_ID, null);

    public BallotOption {
        requireValidId(listId);
        if (candidateId != null) {
            requireValidId(candidateId);
            if (listId.equals(BLANK_ID)) {
                throw new IllegalArgumentException("The blank ballot has no candidate");
            }
        }
    }

    /** Returns "BLANK", "listId" or "listId:candidateId". */
    public String id() {
        return candidateId == null ? listId : listId + SEPARATOR + candidateId;
    }

    public boolean isBlank() {
        return listId.equals(BLANK_ID);
    }

    /**
     * Only plain letters, digits, "-" and "_" are allowed: the separator cannot
     * appear inside an id, and Java and JavaScript produce the same bytes.
     */
    static void requireValidId(String id) {
        if (id == null || !VALID_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid id: " + id);
        }
    }
}
