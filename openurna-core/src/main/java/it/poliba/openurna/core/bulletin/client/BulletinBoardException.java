package it.poliba.openurna.core.bulletin.client;

/** The bulletin board refused a request or did not answer. */
public class BulletinBoardException extends RuntimeException {

    private final boolean refused;

    private BulletinBoardException(String message, Throwable cause, boolean refused) {
        super(message, cause);
        this.refused = refused;
    }

    static BulletinBoardException refused(int status) {
        return new BulletinBoardException("The bulletin board refused the request: " + status, null, true);
    }

    static BulletinBoardException unavailable(String reason, Throwable cause) {
        return new BulletinBoardException("The bulletin board is not available: " + reason, cause, false);
    }

    /** True if the board answered and refused this request; false if it cannot be used now. */
    public boolean isRefused() {
        return refused;
    }
}
