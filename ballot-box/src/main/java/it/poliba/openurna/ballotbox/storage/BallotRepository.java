package it.poliba.openurna.ballotbox.storage;

import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.IllegalPhaseException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Accepted ballots and used tokens, always saved together (RNF3, RNF5).
 */
@Repository
public class BallotRepository {

    private final JdbcClient jdbc;
    private final ElectionRepository elections;

    public BallotRepository(JdbcClient jdbc, ElectionRepository elections) {
        this.jdbc = jdbc;
        this.elections = elections;
    }

    /**
     * Saves the ballot and marks its token as used, in one transaction: either both
     * are saved or none. Sending the same ballot again changes nothing, so a voter
     * who lost the answer can retry.
     *
     * @return false if the token was already used for a different ballot
     * @throws IllegalPhaseException if the vote is not open any more
     */
    @Transactional
    public boolean save(EncryptedBallot ballot, VotingToken token) {
        elections.findAndLockPhase(ballot.electionId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown election: " + ballot.electionId()))
                .toElection()
                .castBallot(ballot);

        int inserted = jdbc.sql("""
                INSERT INTO spent_token (election_id, token_value, receipt_hash)
                VALUES (:election, :token, :receipt)
                ON CONFLICT (election_id, token_value) DO NOTHING
                """)
                .param("election", ballot.electionId())
                .param("token", token.value())
                .param("receipt", ballot.receiptHash())
                .update();
        if (inserted == 0) {
            return isAvailable(ballot, token);
        }
        jdbc.sql("""
                INSERT INTO ballot (election_id, token_value, token_signature, content)
                VALUES (:election, :token, :signature, :content)
                """)
                .param("election", ballot.electionId())
                .param("token", token.value())
                .param("signature", token.signature())
                .param("content", ballot.canonicalBytes())
                .update();
        return true;
    }

    /** Returns true if the token was never used, or was used for this same ballot. */
    public boolean isAvailable(EncryptedBallot ballot, VotingToken token) {
        Optional<String> receipt = jdbc.sql("""
                SELECT receipt_hash FROM spent_token
                WHERE election_id = :election AND token_value = :token
                """)
                .param("election", ballot.electionId())
                .param("token", token.value())
                .query(String.class)
                .optional();
        return receipt.isEmpty() || receipt.get().equals(ballot.receiptHash());
    }
}
