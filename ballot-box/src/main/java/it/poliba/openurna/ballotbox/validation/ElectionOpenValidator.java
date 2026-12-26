package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.core.election.ElectionPhase;

/**
 * First check: the election exists, is open and has the key that encrypts the ballots (RF10).
 * The phase is checked again
 * when the ballot is saved, because it can change in the meantime.
 */
public class ElectionOpenValidator extends BallotValidator {

    private final ElectionRepository elections;

    public ElectionOpenValidator(ElectionRepository elections) {
        super(RejectionReason.ELECTION_NOT_OPEN);
        this.elections = elections;
    }

    @Override
    protected boolean check(BallotSubmission submission) {
        return elections.find(submission.electionId())
                .filter(election -> election.toElection().phase() == ElectionPhase.OPEN)
                .filter(election -> election.electionKey() != null)
                .isPresent();
    }
}
