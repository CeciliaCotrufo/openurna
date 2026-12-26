package it.poliba.openurna.core.bulletin.payload;

import java.util.Objects;

/**
 * Content of the SEAL entry, written by the ballot box after the closing (RF10).
 *
 * @param voteCount number of ballots published for the election
 */
public record SealPayload(String electionId, int voteCount) {

    public SealPayload {
        Objects.requireNonNull(electionId, "electionId");
        if (voteCount < 0) {
            throw new IllegalArgumentException("The count cannot be negative");
        }
    }
}
