package it.poliba.openurna.scrutineer.dkg;

/** Progress of the key generation of one election, as read by the commission panel. */
public enum DkgStatus {
    NOT_STARTED,
    RUNNING,
    COMPLETED,
    FAILED
}