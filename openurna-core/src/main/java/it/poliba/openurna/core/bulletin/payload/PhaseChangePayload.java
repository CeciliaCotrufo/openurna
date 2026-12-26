package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.election.ElectionPhase;

/** Content of a PHASE_CHANGE entry, written by the commission panel (RF10, RF11). */
public record PhaseChangePayload(String electionId, ElectionPhase phase) {
}
