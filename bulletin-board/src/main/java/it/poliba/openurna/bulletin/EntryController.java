package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Optional;

/** REST API of the bulletin board: the components add entries, everybody can read them. */
@RestController
class EntryController {

    /** Where the server puts the certificate shown by the caller, already checked with our authority. */
    private static final String CLIENT_CERTIFICATES = "jakarta.servlet.request.X509Certificate";

    private final BulletinBoardService board;
    private final SenderAuthenticator authenticator;

    EntryController(BulletinBoardService board, SenderAuthenticator authenticator) {
        this.board = board;
        this.authenticator = authenticator;
    }

    @PostMapping("/entries/{type}")
    EntryResponse append(@RequestAttribute(name = CLIENT_CERTIFICATES, required = false) X509Certificate[] client,
                         @PathVariable EntryType type,
                         @RequestHeader(name = "X-Sender-Signature", required = false) String signature,
                         @RequestBody byte[] json) throws GeneralSecurityException {
        String caller = client == null ? null : ComponentCertificates.componentName(client[0]);
        AuthenticatedSender sender = authenticator.authenticate(caller, type, json, signature);
        return EntryResponse.of(board.append(type, json, sender.name(), sender.signature()));
    }

    @GetMapping("/entries")
    List<EntryResponse> page(@RequestParam(defaultValue = "0") long from,
                             @RequestParam(defaultValue = "100") int limit) {
        return board.page(from, limit).stream().map(EntryResponse::of).toList();
    }

    @GetMapping("/entries/head")
    ResponseEntity<EntryResponse> head() {
        return orNotFound(board.head());
    }

    @GetMapping("/entries/latest")
    ResponseEntity<EntryResponse> latest(@RequestParam EntryType type) {
        return orNotFound(board.latest(type));
    }

    @GetMapping("/receipts")
    List<String> receipts() {
        return board.receiptHashes();
    }

    @ExceptionHandler
    ProblemDetail invalid(InvalidEntryException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail forbidden(ForbiddenSenderException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail conflict(EntryConflictException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    private static ResponseEntity<EntryResponse> orNotFound(Optional<EntryRecord> entry) {
        return ResponseEntity.of(entry.map(EntryResponse::of));
    }
}
