package it.poliba.openurna.commission;

import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.tally.ElectionResult;

import java.util.Optional;

/**
 * What the panel needs from the bulletin board. The panel keeps no database: the
 * published configuration and the phase are always read from the board.
 */
public interface ElectionBoard {

    /** Rebuilds the election from CONFIG and the last PHASE_CHANGE; empty if CONFIG is missing. */
    Optional<Election> current();

    /** Writes the CONFIG entry, with the keys created by the scrutineer nodes. */
    void publishConfig(ElectionConfig config, ElectionKeys keys);

    /** Writes a PHASE_CHANGE entry. */
    void publishPhaseChange(String electionId, ElectionPhase phase);

    /** Writes the RESULT entry. */
    void publishResult(String electionId, ElectionResult result);

    /** The published result; empty before the end of the tally. */
    Optional<ElectionResult> result(String electionId);
}
