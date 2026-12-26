package it.poliba.openurna.ballotbox.storage;

import it.poliba.openurna.ballotbox.publishing.PendingBallot;
import it.poliba.openurna.ballotbox.publishing.PublishingProperties;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.IllegalPhaseException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

/**
 * Accepted ballots and used tokens, always saved together (RNF3, RNF5).
 */
@Repository
public class BallotRepository {

    private final JdbcClient jdbc;
    private final ElectionRepository elections;
    private final PublishingProperties publishing;

    public BallotRepository(JdbcClient jdbc, ElectionRepository elections, PublishingProperties publishing) {
        this.jdbc = jdbc;
        this.elections = elections;
        this.publishing = publishing;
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
                INSERT INTO ballot (election_id, token_value, content, publish_at)
                VALUES (:election, :token, :content, :publishAt)
                """)
                .param("election", ballot.electionId())
                .param("token", token.value())
                .param("content", BulletinJson.write(new VotePayload(ballot, token)))
                .param("publishAt", Timestamp.from(publishing.randomPublicationTime()))
                .update();
        return true;
    }

    /** Ballots still to be sent to the bulletin board. */
    public List<PendingBallot> findPending(String electionId) {
        return jdbc.sql("""
                SELECT token_value, content, publish_at FROM ballot
                WHERE election_id = :election AND publish_at IS NOT NULL AND NOT refused
                """)
                .param("election", electionId)
                .query((row, number) -> new PendingBallot(electionId, row.getBytes("token_value"),
                        row.getBytes("content"), row.getTimestamp("publish_at").toInstant()))
                .list();
    }

    /** Deletes the publication time: from now on nothing says when the ballot arrived. */
    public void markPublished(PendingBallot ballot) {
        jdbc.sql("UPDATE ballot SET publish_at = NULL WHERE election_id = :election AND token_value = :token")
                .param("election", ballot.electionId())
                .param("token", ballot.tokenValue())
                .update();
    }

    /** Keeps a ballot that the board does not accept, without sending it again. */
    public void markRefused(PendingBallot ballot) {
        jdbc.sql("UPDATE ballot SET refused = TRUE WHERE election_id = :election AND token_value = :token")
                .param("election", ballot.electionId())
                .param("token", ballot.tokenValue())
                .update();
    }

    /** True if every ballot of the election is on the board: none is waiting or refused. */
    public boolean areAllPublished(String electionId) {
        return jdbc.sql("SELECT NOT EXISTS (SELECT 1 FROM ballot WHERE election_id = :election AND publish_at IS NOT NULL)")
                .param("election", electionId)
                .query(Boolean.class)
                .single();
    }

    public int count(String electionId) {
        return jdbc.sql("SELECT count(*) FROM ballot WHERE election_id = :election")
                .param("election", electionId)
                .query(Integer.class)
                .single();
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
