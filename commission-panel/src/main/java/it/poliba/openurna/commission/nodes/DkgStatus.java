package it.poliba.openurna.commission.nodes;

/** Distributed key generation as seen by one node. */
public enum DkgStatus {
    NOT_STARTED,
    RUNNING,
    COMPLETED,
    FAILED,
    /** Used only by the panel: the node does not answer. */
    UNREACHABLE
}
