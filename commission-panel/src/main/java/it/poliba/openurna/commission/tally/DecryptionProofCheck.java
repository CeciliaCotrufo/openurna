package it.poliba.openurna.commission.tally;

import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;

import java.util.Map;

/** Checks that a scrutineer decrypted the totals with its own share of the key. */
@FunctionalInterface
public interface DecryptionProofCheck {

    /**
     * @param scrutineer public data of the scrutineer, written in CONFIG
     * @param totals     encrypted total of each option
     */
    boolean isValid(PartialDecryptionPayload partial, ScrutineerKey scrutineer, Map<String, ElGamalCiphertext> totals);
}
