package it.poliba.openurna.core.election;

import it.poliba.openurna.core.crypto.EncryptedBallot;

/**
 * State role of the State pattern: one method for each operation of the election.
 */
interface ElectionState {

    ElectionPhase phase();

    void configure(Election election, ElectionConfig config);

    void open(Election election);

    void castBallot(Election election, EncryptedBallot ballot);

    void close(Election election);

    void startTally(Election election, SealConfirmations confirmations);

    void publishResults(Election election);
}
