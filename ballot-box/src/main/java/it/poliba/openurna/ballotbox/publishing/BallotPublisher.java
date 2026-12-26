package it.poliba.openurna.ballotbox.publishing;

import java.util.List;

/**
 * Component role of the Decorator pattern: publishes the waiting ballots, or only some
 * of them. The others stay in ballot-db and are handed over again at the next round.
 */
public interface BallotPublisher {

    void publish(List<PendingBallot> ballots);
}
