package it.poliba.openurna.scrutineer.decryption;

import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.scrutineer.replica.ReplicaStatus;

/**
 * What the scrutineer sees in the page of the node: only public data. The fields of the
 * election are null if the board is empty.
 *
 * @param working true while the node is checking the votes and decrypting
 * @param problem why the last decryption was not published; null if there was no problem
 */
record NodeOverview(int scrutineer, String electionId, String title, ElectionPhase phase, String sealHash,
                    DecryptionStatus decryption, boolean working, String problem, ReplicaStatus replica) {
}
