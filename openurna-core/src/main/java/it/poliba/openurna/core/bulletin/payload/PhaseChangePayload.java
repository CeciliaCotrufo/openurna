package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.election.ElectionPhase;
import java.util.Objects;

/** Content of a PHASE_CHANGE entry, written by the commission panel (RF10, RF11). */
public record PhaseChangePayload(String electionId, ElectionPhase phase) {

    public PhaseChangePayload {
        Objects.requireNonNull(electionId, "electionId");
        Objects.requireNonNull(phase, "phase");
    }
}
