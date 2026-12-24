package it.poliba.openurna.ballotbox.validation;

/**
 * Handler role of the Chain of Responsibility pattern: runs its own check and, if
 * it passes, hands the ballot to the next validator. The first failed check stops
 * the chain (RF5, RNF3).
 */
public abstract class BallotValidator {

    private final RejectionReason reason;
    private BallotValidator next;

    /** @param reason given to the voter when the check of this validator fails */
    protected BallotValidator(RejectionReason reason) {
        this.reason = reason;
    }

    /** Sets the following validator and returns it, so that the calls can be chained. */
    public BallotValidator setNext(BallotValidator next) {
        this.next = next;
        return next;
    }

    public final ValidationResult validate(BallotSubmission submission) {
        if (!check(submission)) {
            return new ValidationResult(reason);
        }
        return next == null ? ValidationResult.VALID : next.validate(submission);
    }

    protected abstract boolean check(BallotSubmission submission);
}
