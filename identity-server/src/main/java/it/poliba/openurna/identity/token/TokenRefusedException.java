package it.poliba.openurna.identity.token;

/** The student cannot receive a voting token. */
public class TokenRefusedException extends RuntimeException {

    /** Why the token was refused. */
    public enum Reason {
        VOTE_NOT_OPEN,
        NOT_ELIGIBLE,
        ALREADY_ISSUED
    }

    private final Reason reason;

    public TokenRefusedException(Reason reason) {
        super("Voting token refused: " + reason);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
