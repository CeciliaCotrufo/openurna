package it.poliba.openurna.ballotbox.publishing;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ConcreteDecorator: waits until there are enough ballots and publishes them in random
 * order, so the position on the board does not reveal who voted first (RNF1).
 */
public class BatchingPublisher extends PublisherDecorator {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final int minBatch;

    public BatchingPublisher(BallotPublisher wrapped, int minBatch) {
        super(wrapped);
        this.minBatch = minBatch;
    }

    @Override
    public void publish(List<PendingBallot> ballots) {
        if (ballots.size() >= minBatch) {
            List<PendingBallot> shuffled = new ArrayList<>(ballots);
            Collections.shuffle(shuffled, RANDOM);
            wrapped.publish(shuffled);
        }
    }
}
