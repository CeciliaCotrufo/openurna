package it.poliba.openurna.core.election;

/**
 * Phases of an election, in order. The names are written in the PHASE_CHANGE
 * entries of the bulletin board.
 */
public enum ElectionPhase {
    CONFIGURING,
    OPEN,
    CLOSED,
    TALLYING,
    PUBLISHED
}
