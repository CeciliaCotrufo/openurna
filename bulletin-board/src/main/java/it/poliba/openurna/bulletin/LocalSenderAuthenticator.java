package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;

/**
 * Only for the local tests without certificates: it trusts everybody and takes the sender from
 * the type of the entry. The signature stays empty, so the nodes and the verifier refuse these entries.
 */
class LocalSenderAuthenticator implements SenderAuthenticator {

    @Override
    public AuthenticatedSender authenticate(String caller, EntryType type, byte[] json, String signature) {
        String name = switch (type) {
            case CONFIG, PHASE_CHANGE, RESULT -> "commission-panel";
            case VOTE, SEAL -> "ballot-box-1";
            case ISSUED_COUNT -> "identity-server";
            case PARTIAL_DECRYPTION -> {
                PartialDecryptionPayload partial = (PartialDecryptionPayload) EntryContent.read(type, json).payload();
                yield "scrutineer-" + partial.scrutineerIndex();
            }
        };
        return new AuthenticatedSender(name, "");
    }
}