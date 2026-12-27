package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.client.PublishedEntry;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.scrutineer.Callers;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;

/** REST API of the local copy: the board sends the entries, the other nodes compare the hashes. */
@RestController
class ReplicaController {

    private final ReplicaService replica;
    private final Callers callers;

    ReplicaController(ReplicaService replica, Callers callers) {
        this.replica = replica;
        this.callers = callers;
    }

    @PostMapping("/replica/entries")
    void receive(HttpServletRequest request, @RequestBody byte[] json) {
        callers.require(request, "bulletin-board");
        replica.receive(BulletinJson.read(json, PublishedEntry.class).toRecord());
    }

    @GetMapping("/replica/hashes/{sequence}")
    ResponseEntity<EntryHash> hash(@PathVariable int sequence) {
        return ResponseEntity.of(replica.hashAt(sequence));
    }

    @GetMapping("/replica")
    ReplicaStatus status() {
        return replica.status();
    }

    @ExceptionHandler
    ProblemDetail different(ReplicaException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail boardUnreachable(UnreachableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail unreadable(JacksonException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Unreadable JSON");
    }
}
