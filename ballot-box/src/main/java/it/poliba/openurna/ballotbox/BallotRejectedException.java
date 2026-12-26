package it.poliba.openurna.ballotbox;

import it.poliba.openurna.ballotbox.validation.RejectionReason;

/**
 * Thrown when a ballot is not accepted. The token stays valid, unless it was
 * already used.
 */
public class BallotRejectedException extends RuntimeException {

    private final RejectionReason reason;

    public BallotRejectedException(RejectionReason reason) {
        super("Ballot rejected: " + reason);
        this.reason = reason;
    }

    public RejectionReason reason() {
        return reason;
    }
}
