package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.tally.ElectionResult;

/** Content of the RESULT entry, written by the commission panel (RF12). */
public record ResultPayload(String electionId, ElectionResult result) {
}
