package it.poliba.openurna.verifier;

/** The board or a certificate cannot be read, so the verification cannot go on. */
public class VerificationStoppedException extends RuntimeException {

    public VerificationStoppedException(String message) {
        super(message);
    }
}
