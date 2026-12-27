package it.poliba.openurna.ballotbox;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Proof for the voter that the ballot was saved (RF5): the hash can be looked up on
 * the bulletin board (RF7), and with the signature the ballot box cannot deny it.
 *
 * @param signer    replica that signed, or null in the local tests without certificates
 * @param signature signature in Base64, see {@link ReceiptSigner}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Receipt(String electionId, String ballotHash, String signer, String signature) {
}
