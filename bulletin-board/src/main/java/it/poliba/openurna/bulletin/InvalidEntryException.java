package it.poliba.openurna.bulletin;

/** The content of the request does not have the agreed format (HTTP 400). */
public class InvalidEntryException extends RuntimeException {

    public InvalidEntryException(String message, Throwable cause) {
        super(message, cause);
    }
}