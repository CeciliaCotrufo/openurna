package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;

/** Finds out which component sent a request, and checks that it can write that type of entry. */
interface SenderAuthenticator {

    /**
     * @param caller    name in the TLS certificate of who sent the request, or null without certificate
     * @param signature content of the X-Sender-Signature header, or null
     * @throws ForbiddenSenderException if the component cannot write this entry
     */
    AuthenticatedSender authenticate(String caller, EntryType type, byte[] json, String signature);
}
