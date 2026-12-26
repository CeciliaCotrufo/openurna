package it.poliba.openurna.core.election;

import it.poliba.openurna.core.crypto.EncryptedBallot;

/**
 * Refuses every operation. Each concrete state overrides only the operations
 * allowed in its own phase.
 */
abstract class AbstractElectionState implements ElectionState {

    @Override
    public void configure(Election election, ElectionConfig config) {
        throw refused("configure");
    }

    @Override
    public void open(Election election) {
        throw refused("open");
    }

    @Override
    public void castBallot(Election election, EncryptedBallot ballot) {
        throw refused("castBallot");
    }

    @Override
    public void close(Election election) {
        throw refused("close");
    }

    @Override
    public void startTally(Election election, SealConfirmations confirmations) {
        throw refused("startTally");
    }

    @Override
    public void publishResults(Election election) {
        throw refused("publishResults");
    }

    private IllegalPhaseException refused(String operation) {
        return new IllegalPhaseException(operation, phase());
    }
}
