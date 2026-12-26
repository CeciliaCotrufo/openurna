package it.poliba.openurna.ballotbox.publishing;

import java.time.InstantSource;
import java.util.List;

/**
 * ConcreteDecorator: lets through only the ballots whose random time has come, so the
 * publication does not reveal when the student voted (RNF1).
 */
public class RandomDelayPublisher extends PublisherDecorator {

    private final InstantSource clock;

    public RandomDelayPublisher(BallotPublisher wrapped, InstantSource clock) {
        super(wrapped);
        this.clock = clock;
    }

    @Override
    public void publish(List<PendingBallot> ballots) {
        wrapped.publish(ballots.stream()
                .filter(ballot -> !ballot.publishAt().isAfter(clock.instant()))
                .toList());
    }
}
