package it.poliba.openurna.core.election;

import java.util.Objects;

/**
 * The commission prepares the election; the configuration can still change (RF1).
 */
final class ConfiguringState extends AbstractElectionState {

    @Override
    public ElectionPhase phase() {
        return ElectionPhase.CONFIGURING;
    }

    @Override
    public void configure(Election election, ElectionConfig config) {
        election.setConfig(Objects.requireNonNull(config, "config"));
    }

    @Override
    public void open(Election election) {
        if (election.config() == null) {
            throw new IllegalStateException("The election has no configuration yet");
        }
        election.setState(new OpenState());
    }
}
