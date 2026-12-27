package it.poliba.openurna.bulletin;

/** The entry is well formed, but the board cannot accept it in its current state (HTTP 409). */
public class EntryConflictException extends RuntimeException {

    public EntryConflictException(String message) {
        super(message);
    }
}