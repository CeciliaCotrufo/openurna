package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;

import java.util.List;

/**
 * Last and slowest check: the ballot has every option of the election, in order,
 * and its ciphertexts belong to the ElGamal group.
 * The zero-knowledge proofs are not verified yet: until then a dishonest browser
 * could encrypt more than one vote.
 */
public class CiphertextFormatValidator extends BallotValidator {

    private final ElectionRepository elections;

    public CiphertextFormatValidator(ElectionRepository elections) {
        super(RejectionReason.MALFORMED_BALLOT);
        this.elections = elections;
    }

    @Override
    protected boolean check(BallotSubmission submission) {
        EncryptedBallot ballot = submission.ballot();
        return elections.find(ballot.electionId())
                .filter(election -> hasAllOptions(ballot, election.config()))
                .filter(election -> ballot.selections().stream()
                        .allMatch(selection -> selection.ciphertext().isInSubgroup()))
                .isPresent();
    }

    private static boolean hasAllOptions(EncryptedBallot ballot, ElectionConfig config) {
        List<String> expected = config.options().stream().map(BallotOption::id).toList();
        return ballot.selections().stream().map(EncryptedSelection::optionId).toList().equals(expected);
    }
}
