package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;

/** Finds out which component sent a request, and checks that it can write that type of entry. */
interface SenderAuthenticator {

    /** @param signature content of the X-Sender-Signature header, or null */
    AuthenticatedSender authenticate(EntryType type, byte[] json, String signature);
}