package it.poliba.openurna.verifier;

/** One of the public checks on an election (RF9). It uses only the data of the board. */
public interface VerificationCheck {

    /** Name shown to the user. */
    String name();

    CheckResult run(ElectionRecord election);
}
