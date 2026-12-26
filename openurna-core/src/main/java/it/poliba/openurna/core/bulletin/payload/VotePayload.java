package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;

import java.util.Objects;

/** Content of a VOTE entry, written by the ballot box (RF5, RF6). */
public record VotePayload(EncryptedBallot ballot, VotingToken token) {

    public VotePayload {
        Objects.requireNonNull(ballot, "ballot");
        Objects.requireNonNull(token, "token");
    }
}
