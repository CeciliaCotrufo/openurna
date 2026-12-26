package it.poliba.openurna.ballotbox.publishing;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BallotPublisherTest {

    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");

    private final List<PendingBallot> published = new ArrayList<>();
    private final BallotPublisher target = published::addAll;

    private static List<PendingBallot> ballots(int number, Instant publishAt) {
        return IntStream.range(0, number)
                .mapToObj(i -> new PendingBallot("demo-2026", new byte[] {(byte) i}, new byte[0], publishAt))
                .toList();
    }

    @Test
    void onlyBallotsWhoseTimeHasComeAreHandedOver() {
        List<PendingBallot> due = ballots(2, NOW);
        List<PendingBallot> all = new ArrayList<>(due);
        all.addAll(ballots(3, NOW.plusSeconds(1)));

        new RandomDelayPublisher(target, InstantSource.fixed(NOW)).publish(all);

        assertEquals(due, published);
    }

    @Test
    void smallGroupsWait() {
        BallotPublisher batching = new BatchingPublisher(target, 5);

        batching.publish(ballots(4, NOW));
        assertTrue(published.isEmpty());

        batching.publish(ballots(5, NOW));
        assertEquals(5, published.size());
    }

    @Test
    void groupIsShuffled() {
        List<PendingBallot> ballots = ballots(100, NOW);

        new BatchingPublisher(target, 1).publish(ballots);

        assertNotEquals(ballots, published);
        assertEquals(Set.copyOf(ballots), Set.copyOf(published));
    }

    @Test
    void emptyGroupIsNeverPublished() {
        List<Integer> calls = new ArrayList<>();

        new BatchingPublisher(group -> calls.add(group.size()), 1).publish(List.of());

        assertTrue(calls.isEmpty());
    }

    @Test
    void randomTimeIsBetweenTheTwoDelays() {
        PublishingProperties properties =
                new PublishingProperties(Duration.ofMinutes(2), Duration.ofMinutes(10), 5);
        for (int i = 0; i < 1000; i++) {
            Instant before = Instant.now();
            Instant time = properties.randomPublicationTime();
            assertFalse(time.isBefore(before.plusSeconds(119)));
            assertFalse(time.isAfter(Instant.now().plus(Duration.ofMinutes(10))));
        }
    }
}
