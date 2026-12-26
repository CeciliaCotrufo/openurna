package it.poliba.openurna.core.bulletin.payload;

/**
 * Content of the SEAL entry, written by the ballot box after the closing (RF10).
 *
 * @param voteCount number of ballots published for the election
 */
public record SealPayload(String electionId, int voteCount) {
}
