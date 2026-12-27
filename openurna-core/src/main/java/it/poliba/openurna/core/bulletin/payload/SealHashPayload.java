package it.poliba.openurna.core.bulletin.payload;

/**
 * What a scrutineer node answers to {@code GET /seal/{electionId}}: the position and the hash of
 * the SEAL entry in its own copy of the board. The same hash means the same whole board (RNF2).
 */
public record SealHashPayload(String electionId, int scrutineerIndex, long sealSequence, String sealHash) {
}
