package it.poliba.openurna.verifier;

/** Takes the place of the signatures in the report when they are not checked: it never passes. */
public final class SkippedSignatures implements VerificationCheck {

    @Override
    public String name() {
        return "Firme delle voci";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        return CheckResult.notExecuted("saltate con l'opzione --insecure");
    }
}
