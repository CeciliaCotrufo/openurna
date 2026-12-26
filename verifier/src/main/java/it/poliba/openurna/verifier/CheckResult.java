package it.poliba.openurna.verifier;

/**
 * Outcome of one check.
 *
 * @param message what was checked, or what is wrong, shown to the user
 */
public record CheckResult(Outcome outcome, String message) {

    /** NOT_EXECUTED is a check that cannot be done yet: it never counts as passed. */
    public enum Outcome {
        PASSED,
        FAILED,
        NOT_EXECUTED
    }

    static CheckResult passed(String message) {
        return new CheckResult(Outcome.PASSED, message);
    }

    static CheckResult failed(String message) {
        return new CheckResult(Outcome.FAILED, message);
    }

    static CheckResult notExecuted(String message) {
        return new CheckResult(Outcome.NOT_EXECUTED, message);
    }
}
