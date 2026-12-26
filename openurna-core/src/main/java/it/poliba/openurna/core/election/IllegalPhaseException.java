package it.poliba.openurna.core.election;

/**
 * Thrown when an operation is not allowed in the current phase of the election.
 */
public class IllegalPhaseException extends IllegalStateException {

    public IllegalPhaseException(String operation, ElectionPhase phase) {
        super("Operation " + operation + " is not allowed in phase " + phase);
    }
}
