package it.poliba.openurna.scrutineer.decryption;

/** Progress of the partial decryption of this node, as read by the commission panel. */
public enum DecryptionStatus {
    /** The tally of this election has not started in the local copy of the board. */
    NOT_READY,
    /** The scrutineer has to confirm from the page of this node. */
    WAITING_CONFIRMATION,
    PUBLISHED
}
