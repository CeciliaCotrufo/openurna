package it.poliba.openurna.identity.token;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The requested election does not exist on this server. */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class UnknownElectionException extends RuntimeException {

    public UnknownElectionException(String electionId) {
        super("Unknown election: " + electionId);
    }
}
