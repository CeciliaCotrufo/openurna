package it.poliba.openurna.scrutineer.decryption;

import it.poliba.openurna.scrutineer.dkg.AnswerSigner;
import it.poliba.openurna.scrutineer.dkg.SignedAnswer;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** REST API of the tally: the panel reads the progress, the scrutineer confirms from the page of the node. */
@RestController
class DecryptionController {

    record DecryptionAnswer(DecryptionStatus status) {
    }

    record Confirmation(String password) {
    }

    private final DecryptionService service;
    private final AnswerSigner signer;
    private final ScrutineerPassword password;

    DecryptionController(DecryptionService service, AnswerSigner signer, ScrutineerPassword password) {
        this.service = service;
        this.signer = signer;
        this.password = password;
    }

    @GetMapping("/seal/{electionId}")
    ResponseEntity<SignedAnswer> seal(@PathVariable String electionId) {
        return ResponseEntity.of(service.seal(electionId).map(signer::sign));
    }

    @GetMapping("/decryption/{electionId}")
    DecryptionAnswer status(@PathVariable String electionId) {
        return new DecryptionAnswer(service.status(electionId));
    }

    @GetMapping("/overview")
    NodeOverview overview() {
        return service.overview();
    }

    /** The password is asked every time, so there is no session that another site could use. */
    @PostMapping("/decryption/{electionId}/confirmation")
    ResponseEntity<Void> confirm(@PathVariable String electionId, @RequestBody Confirmation confirmation)
            throws InterruptedException {
        if (!password.matches(confirmation.password())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        service.confirm(electionId);
        return ResponseEntity.accepted().build();
    }

    @ExceptionHandler
    ProblemDetail refused(DecryptionException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }
}
