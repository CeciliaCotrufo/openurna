package it.poliba.openurna.ballotbox.publishing;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/**
 * How the ballots are hidden among the others before the publication.
 *
 * @param minBatch the smallest group that is published while the vote is open
 */
@ConfigurationProperties("openurna.publishing")
public record PublishingProperties(Duration minDelay, Duration maxDelay, int minBatch) {

    private static final SecureRandom RANDOM = new SecureRandom();

    public PublishingProperties {
        if (minDelay.isNegative() || maxDelay.compareTo(minDelay) <= 0 || minBatch < 1) {
            throw new IllegalArgumentException("Invalid publishing delay or batch");
        }
    }

    /** Random time between the two delays, for a ballot received now. */
    public Instant randomPublicationTime() {
        return Instant.now().plusMillis(RANDOM.nextLong(minDelay.toMillis(), maxDelay.toMillis()));
    }
}
