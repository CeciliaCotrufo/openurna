package it.poliba.openurna.core.election;

import it.poliba.openurna.core.crypto.EncryptedBallot;

import java.util.Objects;

/**
 * Students can vote; the configuration can no longer change.
 */
final class OpenState extends AbstractElectionState {

    @Override
    public ElectionPhase phase() {
        return ElectionPhase.OPEN;
    }

    /** Only accepts the ballot: its validation and storage belong to the ballot box. */
    @Override
    public void castBallot(Election election, EncryptedBallot ballot) {
        Objects.requireNonNull(ballot, "ballot");
    }

    @Override
    public void close(Election election) {
        election.setState(new ClosedState());
    }
}
