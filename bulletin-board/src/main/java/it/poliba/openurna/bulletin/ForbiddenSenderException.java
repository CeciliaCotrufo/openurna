package it.poliba.openurna.bulletin;

/** Who sent the request cannot write this entry, or did not prove who it is (HTTP 403). */
class ForbiddenSenderException extends RuntimeException {

    ForbiddenSenderException(String message) {
        super(message);
    }
}
