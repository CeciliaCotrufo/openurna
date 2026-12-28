package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.ballotbox.storage.StoredElection;
import it.poliba.openurna.core.CryptoContext;
import it.poliba.openurna.core.crypto.BallotVerifier;
import it.poliba.openurna.core.election.BallotOption;

import java.util.List;

/**
 * Last and slowest check: the ballot has every option of the election, in order, and its
 * proofs show that it contains exactly one choice (RF5). Nothing is decrypted: the ballot box
 * never knows the vote (RNF1).
 */
public class CiphertextFormatValidator extends BallotValidator {

    private final ElectionRepository elections;
    private final CryptoContext crypto;

    public CiphertextFormatValidator(ElectionRepository elections, CryptoContext crypto) {
        super(RejectionReason.MALFORMED_BALLOT);
        this.elections = elections;
        this.crypto = crypto;
    }

    @Override
    protected boolean check(BallotSubmission submission) {
        return elections.find(submission.electionId())
                .filter(election -> hasValidProofs(submission, election))
                .isPresent();
    }

    /** The proofs also cover the token: a ballot copied from the board is refused. */
    private boolean hasValidProofs(BallotSubmission submission, StoredElection election) {
        List<String> options = election.config().options().stream().map(BallotOption::id).toList();
        return BallotVerifier.isValid(submission.ballot(), election.config().electionId(),
                submission.token().value(), options,
                crypto.keysOf(election.tokenKey(), election.electionKey()).electionPublicKey());
    }
}
