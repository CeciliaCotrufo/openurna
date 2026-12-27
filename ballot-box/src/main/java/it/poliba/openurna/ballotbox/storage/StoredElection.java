package it.poliba.openurna.ballotbox.storage;

import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;

import java.math.BigInteger;

/**
 * What the ballot box knows about an election.
 *
 * @param tokenKey    public key of the voting tokens (X.509 encoding)
 * @param electionKey public key that encrypts the ballots; null if CONFIG does not contain it
 * @param phase       last phase read from the bulletin board
 */
public record StoredElection(ElectionConfig config, byte[] tokenKey, BigInteger electionKey, ElectionPhase phase) {

    /** Rebuilds the election, whose current state decides if votes are accepted (RF10). */
    public Election toElection() {
        return Election.restore(config, phase);
    }
}
