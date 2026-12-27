package it.poliba.openurna.scrutineer.dkg;

import org.springframework.http.HttpStatus;

/** The key generation cannot go on. The status is the answer for who sent the request. */
class DkgException extends RuntimeException {

    private final HttpStatus status;

    DkgException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    HttpStatus status() {
        return status;
    }
}