package it.poliba.openurna.core.election;

/**
 * No more votes are accepted (RF10). The tally starts only when the scrutineer
 * nodes confirm the sealed bulletin board (RF11).
 */
final class ClosedState extends AbstractElectionState {

    @Override
    public ElectionPhase phase() {
        return ElectionPhase.CLOSED;
    }

    @Override
    public void startTally(Election election, SealConfirmations confirmations) {
        if (!confirmations.allowTally()) {
            throw new IllegalStateException("The bulletin board is not confirmed: " + confirmations);
        }
        election.setState(new TallyingState());
    }
}
