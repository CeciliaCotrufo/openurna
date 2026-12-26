package it.poliba.openurna.commission.nodes;

/** Partial decryption of one scrutineer, who confirms it from their own node. */
public enum DecryptionStatus {
    NOT_READY,
    WAITING_CONFIRMATION,
    PUBLISHED,
    /** Used only by the panel: the node does not answer. */
    UNREACHABLE
}
