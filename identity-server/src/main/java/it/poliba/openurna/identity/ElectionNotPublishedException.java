package it.poliba.openurna.identity;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * The configuration of the election was not read from the bulletin board yet, so nobody can
 * say who has the right to vote. It is not a "no": the request can be repeated later.
 */
@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class ElectionNotPublishedException extends RuntimeException {

    public ElectionNotPublishedException(String electionId) {
        super("The election is not on the bulletin board: " + electionId);
    }
}
