package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.core.crypto.TokenSignature;

/**
 * Second check: the token was signed by the identity server for this election.
 */
public class TokenSignatureValidator extends BallotValidator {

    private final ElectionRepository elections;

    public TokenSignatureValidator(ElectionRepository elections) {
        super(RejectionReason.INVALID_TOKEN);
        this.elections = elections;
    }

    @Override
    protected boolean check(BallotSubmission submission) {
        return elections.find(submission.electionId())
                .filter(election -> TokenSignature.isValid(submission.token(), election.tokenKey()))
                .isPresent();
    }
}
