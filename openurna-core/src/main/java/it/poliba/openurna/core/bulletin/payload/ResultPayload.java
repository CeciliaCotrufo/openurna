package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.tally.ElectionResult;
import java.util.Objects;

/** Content of the RESULT entry, written by the commission panel (RF12). */
public record ResultPayload(String electionId, ElectionResult result) {

    public ResultPayload {
        Objects.requireNonNull(electionId, "electionId");
        Objects.requireNonNull(result, "result");
    }
}