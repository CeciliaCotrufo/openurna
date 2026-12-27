package it.poliba.openurna.commission.tally;

/** The votes cannot be counted. The message is shown to the commission, so it is in Italian. */
public class TallyException extends RuntimeException {

    public TallyException(String message) {
        super(message);
    }

    public TallyException(String message, Throwable cause) {
        super(message, cause);
    }
}
