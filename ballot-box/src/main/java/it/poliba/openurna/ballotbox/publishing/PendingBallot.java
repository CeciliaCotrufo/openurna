package it.poliba.openurna.ballotbox.publishing;

import java.time.Instant;

/**
 * A saved ballot that is waiting to be published.
 *
 * @param json      content of the VOTE entry
 * @param publishAt random time before which the ballot is not published
 */
public record PendingBallot(String electionId, byte[] tokenValue, byte[] json, Instant publishAt) {
}
