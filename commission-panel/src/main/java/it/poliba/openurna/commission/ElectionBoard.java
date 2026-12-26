package it.poliba.openurna.commission;

import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;

import java.util.Optional;

/**
 * What the panel needs from the bulletin board. The panel keeps no database: the
 * published configuration and the phase are always read from the board.
 */
public interface ElectionBoard {

    /** Rebuilds the election from CONFIG and the last PHASE_CHANGE; empty if CONFIG is missing. */
    Optional<Election> current();

    /** Writes the CONFIG entry. */
    void publishConfig(ElectionConfig config);

    /** Writes a PHASE_CHANGE entry. */
    void publishPhaseChange(String electionId, ElectionPhase phase);
}
