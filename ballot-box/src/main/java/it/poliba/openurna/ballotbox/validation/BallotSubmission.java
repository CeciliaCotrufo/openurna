package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;

import java.util.Objects;

/**
 * What the voter's browser sends to the ballot box: the encrypted ballot and the
 * anonymous token that allows to cast it (RF5).
 */
public record BallotSubmission(EncryptedBallot ballot, VotingToken token) {

    public BallotSubmission {
        Objects.requireNonNull(ballot, "ballot");
        Objects.requireNonNull(token, "token");
    }

    public String electionId() {
        return ballot.electionId();
    }
}
