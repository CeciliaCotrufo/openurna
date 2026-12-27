package it.poliba.openurna.scrutineer.dkg;

/**
 * Answer for the commission panel, signed by this node.
 *
 * @param payload     bytes of a JSON, exactly as they were signed (Base64 in the answer)
 * @param signature   ECDSA P-256 on the payload (Base64); null in the local tests without certificates
 * @param certificate certificate of the signing key in PEM format; null without certificates
 */
public record SignedAnswer(byte[] payload, byte[] signature, String certificate) {
}