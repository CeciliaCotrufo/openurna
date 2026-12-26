package it.poliba.openurna.core.election;

/**
 * The totals are being decrypted and counted (RF11).
 */
final class TallyingState extends AbstractElectionState {

    @Override
    public ElectionPhase phase() {
        return ElectionPhase.TALLYING;
    }

    @Override
    public void publishResults(Election election) {
        election.setState(new PublishedState());
    }
}
