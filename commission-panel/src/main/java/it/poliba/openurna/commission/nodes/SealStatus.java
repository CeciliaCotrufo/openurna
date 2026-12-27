package it.poliba.openurna.commission.nodes;

/** Final hash of the board as seen by one node, compared with the one read by the panel. */
public enum SealStatus {
    CONFIRMED,
    DIFFERENT,
    NOT_RECEIVED,
    UNREACHABLE
}
