package it.poliba.openurna.commission;

import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import org.springframework.context.annotation.Primary;

import java.util.Optional;

/**
 * Board kept in memory, so that the tests of the panel do not need the real one.
 */
@Primary
public class InMemoryElectionBoard implements ElectionBoard {

    private ElectionConfig config;
    private ElectionPhase phase;

    @Override
    public synchronized Optional<Election> current() {
        return Optional.ofNullable(config).map(published -> Election.restore(published, phase));
    }

    @Override
    public synchronized void publishConfig(ElectionConfig config, ElectionKeys keys) {
        this.config = config;
        this.phase = ElectionPhase.CONFIGURING;
    }

    @Override
    public synchronized void publishPhaseChange(String electionId, ElectionPhase phase) {
        this.phase = phase;
    }
}
