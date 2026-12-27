package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.PayloadEntry;
import it.poliba.openurna.core.bulletin.SenderKeys;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.crypto.EcdsaSigner;

import java.security.PublicKey;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Accepts an entry only from the component that can write it, recognized by its TLS certificate,
 * and only if the component also signed the content: later it cannot deny it (RNF2).
 */
class CertificateSenderAuthenticator implements SenderAuthenticator {

    private final SenderKeys certificates;
    private final Map<String, PublicKey> keys = new ConcurrentHashMap<>();

    /** @param certificates reads the signing key of a component from its certificate; used once for each one */
    CertificateSenderAuthenticator(SenderKeys certificates) {
        this.certificates = certificates;
    }

    @Override
    public AuthenticatedSender authenticate(String caller, EntryType type, byte[] json, String signature) {
        if (caller == null || !type.canBeWrittenBy(caller)) {
            throw new ForbiddenSenderException(caller + " cannot write " + type);
        }
        if (signature == null || !isSignedBy(caller, type, json, signature)) {
            throw new ForbiddenSenderException("The signature of " + caller + " is missing or wrong");
        }
        if (type == EntryType.PARTIAL_DECRYPTION && !caller.equals("scrutineer-" + scrutineerIndex(json))) {
            throw new ForbiddenSenderException(caller + " cannot write for another scrutineer");
        }
        return new AuthenticatedSender(caller, signature);
    }

    private boolean isSignedBy(String component, EntryType type, byte[] json, String signature) {
        PublicKey key = keys.computeIfAbsent(component, certificates::keyOf);
        try {
            return EcdsaSigner.verify(key, PayloadEntry.senderBytes(type, json), Base64.getDecoder().decode(signature));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static int scrutineerIndex(byte[] json) {
        return ((PartialDecryptionPayload) EntryContent.read(EntryType.PARTIAL_DECRYPTION, json).payload())
                .scrutineerIndex();
    }
}
