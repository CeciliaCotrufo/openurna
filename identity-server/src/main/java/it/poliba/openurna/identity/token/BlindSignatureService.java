package it.poliba.openurna.identity.token;

import it.poliba.openurna.identity.EligibilityService;
import it.poliba.openurna.identity.IdentityProvider;
import it.poliba.openurna.identity.board.VotingPhase;
import it.poliba.openurna.identity.token.TokenRefusedException.Reason;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/**
 * Issues the anonymous voting token (RF4): while the vote is open, checks the right to
 * vote, allows one token per student and signs the blinded message.
 * <p>
 * Repeating the same request returns the same signature, so a student who loses
 * the connection does not lose the vote.
 */
@Service
public class BlindSignatureService {

    private final VotingPhase votingPhase;
    private final IdentityProvider identityProvider;
    private final EligibilityService eligibilityService;
    private final ElectionKeyService electionKeys;
    private final IssuedTokenRepository issuedTokens;

    public BlindSignatureService(
            VotingPhase votingPhase,
            IdentityProvider identityProvider,
            EligibilityService eligibilityService,
            ElectionKeyService electionKeys,
            IssuedTokenRepository issuedTokens) {
        this.votingPhase = votingPhase;
        this.identityProvider = identityProvider;
        this.eligibilityService = eligibilityService;
        this.electionKeys = electionKeys;
        this.issuedTokens = issuedTokens;
    }

    /**
     * @param electionId     election the token is for
     * @param session        session of the logged-in student
     * @param blindedMessage token value blinded by the browser
     * @return the blind signature
     * @throws UnknownElectionException if the election does not exist
     * @throws TokenRefusedException    if the vote is not open, the student cannot vote or already has another token
     * @throws IllegalArgumentException if the blinded message is malformed
     */
    public byte[] sign(String electionId, Authentication session, byte[] blindedMessage) {
        BlindSigner signer = electionKeys.signer(electionId);
        return votingPhase.whileOpen(electionId, () -> issue(signer, electionId, session, blindedMessage));
    }

    private byte[] issue(BlindSigner signer, String electionId, Authentication session, byte[] blindedMessage) {
        if (!eligibilityService.isEligible(session)) {
            throw new TokenRefusedException(Reason.NOT_ELIGIBLE);
        }
        // Signed before recording: a malformed message must not use up the student's token
        byte[] signature = signer.sign(blindedMessage);
        String studentId = identityProvider.getVoterAttributes(session).studentId();
        if (!issuedTokens.register(electionId, studentId, blindedMessage)) {
            throw new TokenRefusedException(Reason.ALREADY_ISSUED);
        }
        return signature;
    }
}
