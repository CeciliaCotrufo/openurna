package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.core.CryptoContext;

/**
 * Second check: the token was signed by the identity server for this election.
 */
public class TokenSignatureValidator extends BallotValidator {

    private final ElectionRepository elections;
    private final CryptoContext crypto;

    public TokenSignatureValidator(ElectionRepository elections, CryptoContext crypto) {
        super(RejectionReason.INVALID_TOKEN);
        this.elections = elections;
        this.crypto = crypto;
    }

    @Override
    protected boolean check(BallotSubmission submission) {
        return elections.find(submission.electionId())
                .map(election -> crypto.keysOf(election.tokenKey(), election.electionKey()))
                .filter(keys -> keys.hasSigned(submission.token()))
                .isPresent();
    }
}
