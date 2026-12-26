package it.poliba.openurna.ballotbox.publishing;

/**
 * Decorator role of the Decorator pattern: chooses which ballots, and in which order, are
 * handed over to the publisher it contains.
 */
public abstract class PublisherDecorator implements BallotPublisher {

    protected final BallotPublisher wrapped;

    protected PublisherDecorator(BallotPublisher wrapped) {
        this.wrapped = wrapped;
    }
}
