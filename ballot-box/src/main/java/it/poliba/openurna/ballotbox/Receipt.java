package it.poliba.openurna.ballotbox;

/**
 * Proof for the voter that the ballot was saved (RF5): the hash can be looked up on
 * the bulletin board (RF7). The signature of the ballot box is not included yet.
 */
public record Receipt(String electionId, String ballotHash) {
}
