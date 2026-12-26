package it.poliba.openurna.identity.token;

import it.poliba.openurna.identity.token.TokenRefusedException.Reason;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * API used by the browser to obtain the voting token (RF4). Binary values are
 * exchanged in Base64.
 */
@RestController
public class BlindSignatureController {

    /** Public key of the election, X.509 format. */
    public record TokenKey(byte[] publicKey) {
    }

    /** Request: token value blinded by the browser. */
    public record BlindedToken(byte[] blindedMessage) {
    }

    /** Response: signature that the browser must unblind. */
    public record BlindSignature(byte[] blindSignature) {
    }

    private final ElectionKeyService electionKeys;
    private final BlindSignatureService signatures;

    public BlindSignatureController(ElectionKeyService electionKeys, BlindSignatureService signatures) {
        this.electionKeys = electionKeys;
        this.signatures = signatures;
    }

    @GetMapping("/elections/{electionId}/token-key")
    public TokenKey tokenKey(@PathVariable String electionId) {
        return new TokenKey(electionKeys.publicKey(electionId));
    }

    @PostMapping("/elections/{electionId}/blind-signatures")
    public BlindSignature sign(
            @PathVariable String electionId, @RequestBody BlindedToken request, Authentication session) {
        return new BlindSignature(signatures.sign(electionId, session, request.blindedMessage()));
    }

    @ExceptionHandler
    ProblemDetail refused(TokenRefusedException e) {
        HttpStatus status = e.reason() == Reason.ALREADY_ISSUED ? HttpStatus.CONFLICT : HttpStatus.FORBIDDEN;
        return ProblemDetail.forStatusAndDetail(status, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail malformed(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
