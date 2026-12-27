package it.poliba.openurna.ballotbox;

import it.poliba.openurna.ballotbox.validation.RejectionReason;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.io.InputStream;

/**
 * Receives the ballots from the browser of the students (RF5). The ballot box asks no login
 * and reads no cookie: only the anonymous token gives the right to vote (RNF1).
 */
@RestController
public class BallotController {

    /** Much more than a real ballot: with 100 options it is about 270 KB. */
    static final int MAX_BYTES = 1024 * 1024;

    /** Why the ballot was not accepted, for the page of the voting app. */
    record Refusal(RejectionReason reason) {
    }

    private final BallotBoxService service;

    public BallotController(BallotBoxService service) {
        this.service = service;
    }

    /**
     * The body has the format of a VOTE entry. Sending the same ballot again gives the same
     * receipt, so the browser can retry if the answer is lost.
     */
    @PostMapping(path = "/ballots", consumes = "application/json")
    ResponseEntity<Receipt> castBallot(InputStream body) throws IOException {
        byte[] json = body.readNBytes(MAX_BYTES + 1);
        if (json.length > MAX_BYTES) {
            return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).build();
        }
        VotePayload vote = BulletinJson.read(json, VotePayload.class);
        if (vote == null) {
            throw new BallotRejectedException(RejectionReason.MALFORMED_BALLOT);
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.castBallot(vote.ballot(), vote.token()));
    }

    @ExceptionHandler(BallotRejectedException.class)
    ResponseEntity<Refusal> rejected(BallotRejectedException e) {
        HttpStatus status = switch (e.reason()) {
            case MALFORMED_BALLOT -> HttpStatus.BAD_REQUEST;
            case INVALID_TOKEN -> HttpStatus.FORBIDDEN;
            case ELECTION_NOT_OPEN, TOKEN_ALREADY_USED -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).body(new Refusal(e.reason()));
    }

    /** The error is not logged, because its message can contain parts of the ballot (RNF1). */
    @ExceptionHandler(JacksonException.class)
    ResponseEntity<Refusal> unreadable() {
        return ResponseEntity.badRequest().body(new Refusal(RejectionReason.MALFORMED_BALLOT));
    }
}
