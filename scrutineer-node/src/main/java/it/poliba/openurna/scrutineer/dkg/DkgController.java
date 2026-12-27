package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.DkgMessage;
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

/** REST API of the key generation: the panel starts it, the nodes exchange their messages. */
@RestController
class DkgController {

    record DkgAnswer(DkgStatus status) {
    }

    private final DkgService service;
    private final AnswerSigner signer;
    private final Callers callers;

    DkgController(DkgService service, AnswerSigner signer, Callers callers) {
        this.service = service;
        this.signer = signer;
        this.callers = callers;
    }

    @PostMapping("/dkg")
    void start(HttpServletRequest request, @RequestBody byte[] json) {
        callers.require(request, "commission-panel");
        service.start(BulletinJson.read(json, DkgRequest.class));
    }

    /** A node can only send its own messages: nobody else can choose its share of the key. */
    @PostMapping("/dkg/messages")
    void receive(HttpServletRequest request, @RequestBody byte[] json) {
        DkgMessage message = BulletinJson.read(json, DkgMessage.class);
        callers.require(request, "scrutineer-" + message.scrutineerIndex());
        service.receive(message);
    }

    @GetMapping("/dkg/{electionId}")
    DkgAnswer status(@PathVariable String electionId) {
        return new DkgAnswer(service.status(electionId));
    }

    @GetMapping("/dkg/{electionId}/public")
    ResponseEntity<SignedAnswer> publicData(@PathVariable String electionId) {
        return ResponseEntity.of(service.publicData(electionId).map(signer::sign));
    }

    @ExceptionHandler
    ProblemDetail refused(DkgException e) {
        return ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail unreadable(JacksonException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Unreadable JSON");
    }

    @ExceptionHandler
    ProblemDetail boardUnavailable(BulletinBoardException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}