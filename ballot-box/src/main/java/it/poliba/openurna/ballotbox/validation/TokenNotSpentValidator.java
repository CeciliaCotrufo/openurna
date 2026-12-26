package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.storage.BallotRepository;

/**
 * Third check: the token was not used for another ballot (RNF3). The final word is
 * left to the database, when the ballot is saved: this check only avoids useless work.
 */
public class TokenNotSpentValidator extends BallotValidator {

    private final BallotRepository ballots;

    public TokenNotSpentValidator(BallotRepository ballots) {
        super(RejectionReason.TOKEN_ALREADY_USED);
        this.ballots = ballots;
    }

    @Override
    protected boolean check(BallotSubmission submission) {
        return ballots.isAvailable(submission.ballot(), submission.token());
    }
}
