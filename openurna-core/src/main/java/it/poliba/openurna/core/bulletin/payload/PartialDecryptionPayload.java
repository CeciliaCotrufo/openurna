package it.poliba.openurna.core.bulletin.payload;

import java.util.List;

/**
 * Content of a PARTIAL_DECRYPTION entry, written by a scrutineer node (RF11).
 *
 * @param scrutineerIndex number of the node in the key generation, from 1
 * @param sealHash        hash of the SEAL entry: the node decrypts only that board
 * @param shares          one for each option of the ballot paper
 */
public record PartialDecryptionPayload(String electionId, int scrutineerIndex, String sealHash,
                                       List<DecryptionShare> shares) {

    public PartialDecryptionPayload {
        shares = List.copyOf(shares);
    }
}
