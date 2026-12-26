package it.poliba.openurna.core.bulletin.client;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.crypto.CanonicalEncoding;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Base64;

/**
 * Signature of the component that sends an entry (non-repudiation): ECDSA P-256 on the
 * type, a new line and the bytes of the JSON, in Base64, in a header. The type is signed
 * too, so a content cannot be published again as an entry of another type.
 */
final class SenderSignature {

    static final String HEADER = "X-Sender-Signature";

    private SenderSignature() {
    }

    static String of(EntryType type, byte[] json, PrivateKey key) {
        try {
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initSign(key);
            signature.update(senderBytes(type, json));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("The entry cannot be signed", e);
        }
    }

    private static byte[] senderBytes(EntryType type, byte[] json) {
        return CanonicalEncoding.concat((type.name() + "\n").getBytes(StandardCharsets.UTF_8), json);
    }
}
