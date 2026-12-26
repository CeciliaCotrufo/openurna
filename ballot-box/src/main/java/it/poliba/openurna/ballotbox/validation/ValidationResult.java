package it.poliba.openurna.ballotbox.validation;

/**
 * Outcome of the validation chain.
 *
 * @param reason why the ballot is refused, or null when it is valid
 */
public record ValidationResult(RejectionReason reason) {

    public static final ValidationResult VALID = new ValidationResult(null);

    public boolean isValid() {
        return reason == null;
    }
}
