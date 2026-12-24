package it.poliba.openurna.core.election;

/**
 * The results are public: this is the last phase and no operation is allowed.
 */
final class PublishedState extends AbstractElectionState {

    @Override
    public ElectionPhase phase() {
        return ElectionPhase.PUBLISHED;
    }
}
