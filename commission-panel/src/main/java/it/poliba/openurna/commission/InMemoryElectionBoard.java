package it.poliba.openurna.commission;

import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Provisional board, kept in memory until the API of the bulletin board is ready.
 * Everything is lost when the panel stops, and no other component sees it.
 */
@Component
public class InMemoryElectionBoard implements ElectionBoard {

    private ElectionConfig config;
    private ElectionPhase phase;

    @Override
    public synchronized Optional<Election> current() {
        return Optional.ofNullable(config).map(published -> Election.restore(published, phase));
    }

    @Override
    public synchronized void publishConfig(ElectionConfig config) {
        this.config = config;
        this.phase = ElectionPhase.CONFIGURING;
    }

    @Override
    public synchronized void publishPhaseChange(String electionId, ElectionPhase phase) {
        this.phase = phase;
    }
}
