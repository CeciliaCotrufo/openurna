package it.poliba.openurna.identity.token;

import java.util.Arrays;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Register of the students who received a voting token, in {@code identity-db}.
 * <p>
 * The {@code UNIQUE (election_id, student_id)} constraint guarantees one token
 * per student even with simultaneous requests (RNF3).
 */
@Repository
public class IssuedTokenRepository {

    private final JdbcClient jdbc;

    public IssuedTokenRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Records the blinded message of a student, if the student has none yet.
     *
     * @return {@code true} if this message is the one recorded for the student,
     *         now or by an earlier request; {@code false} if another one is recorded
     */
    public boolean register(String electionId, String studentId, byte[] blindedMessage) {
        jdbc.sql("""
                INSERT INTO issued_token (election_id, student_id, blinded_message)
                VALUES (:election, :student, :message)
                ON CONFLICT (election_id, student_id) DO NOTHING
                """)
                .param("election", electionId)
                .param("student", studentId)
                .param("message", blindedMessage)
                .update();
        byte[] recorded = jdbc.sql("""
                SELECT blinded_message FROM issued_token
                WHERE election_id = :election AND student_id = :student
                """)
                .param("election", electionId)
                .param("student", studentId)
                .query(byte[].class)
                .single();
        return Arrays.equals(recorded, blindedMessage);
    }

    /** Number of tokens issued for the election. */
    public int count(String electionId) {
        return jdbc.sql("SELECT count(*) FROM issued_token WHERE election_id = :election")
                .param("election", electionId)
                .query(Integer.class)
                .single();
    }
}
