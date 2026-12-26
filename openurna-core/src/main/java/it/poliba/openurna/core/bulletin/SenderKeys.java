package it.poliba.openurna.core.bulletin;

import java.security.PublicKey;

/** Finds the public signing key of a sender (panel, ballot box, identity server, scrutineer). */
@FunctionalInterface
public interface SenderKeys {

    /** Returns the key of the sender, or null if the sender is unknown. */
    PublicKey keyOf(String sender);
}