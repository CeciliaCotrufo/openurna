package it.poliba.openurna.core.bulletin.payload;

import java.util.Objects;

/**
 * Content of an ISSUED_COUNT entry, written by the identity server: everybody can check
 * that the votes are not more than the issued tokens (RNF3).
 *
 * @param finalCount true only for the last one, after the closing: the board waits for it
 *                   before accepting the SEAL entry (RF10)
 */
public record IssuedCountPayload(String electionId, int count, boolean finalCount) {

    public IssuedCountPayload {
        Objects.requireNonNull(electionId, "electionId");
        if (count < 0) {
            throw new IllegalArgumentException("The count cannot be negative");
        }
    }
}