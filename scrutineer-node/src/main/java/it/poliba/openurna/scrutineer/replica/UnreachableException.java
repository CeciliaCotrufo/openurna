package it.poliba.openurna.scrutineer.replica;

/** The bulletin board does not answer now: it is not a proof of tampering, so the node tries again later. */
class UnreachableException extends RuntimeException {

    UnreachableException(String message, Throwable cause) {
        super(message, cause);
    }
}
