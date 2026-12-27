package it.poliba.openurna.ballotbox.storage;

import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigInteger;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Optional;

/**
 * Elections known by the ballot box, copied from the bulletin board into
 * ballot-db so that every replica sees the same phase.
 */
@Repository
public class ElectionRepository {

    private static final String SELECT = "SELECT config, token_key, election_key, phase FROM election WHERE election_id = :id";

    /** Any number, different from the one in schema.sql. */
    private static final long PUBLISHING_LOCK = 8083;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public ElectionRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Saves a new election. An election already saved is not modified. */
    public void save(StoredElection election) {
        jdbc.sql("""
                INSERT INTO election (election_id, config, token_key, election_key, phase)
                VALUES (:id, :config, :tokenKey, :electionKey, :phase)
                ON CONFLICT (election_id) DO NOTHING
                """)
                .param("id", election.config().electionId())
                .param("config", json.writeValueAsString(election.config()))
                .param("tokenKey", election.tokenKey())
                .param("electionKey", toBytes(election.electionKey()), Types.BINARY)
                .param("phase", election.phase().name())
                .update();
    }

    public Optional<StoredElection> find(String electionId) {
        return query(SELECT, electionId);
    }

    /**
     * Reads the election and keeps its phase unchanged until the end of the current
     * transaction. Votes do not block each other, only a phase change has to wait.
     */
    Optional<StoredElection> findAndLockPhase(String electionId) {
        return query(SELECT + " FOR SHARE", electionId);
    }

    /**
     * Moves the election to a new phase, after waiting for the votes being saved.
     * Going back is ignored: an old event read late cannot reopen the vote.
     */
    @Transactional
    public void advancePhase(String electionId, ElectionPhase phase) {
        ElectionPhase current = query(SELECT + " FOR UPDATE", electionId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown election: " + electionId))
                .phase();
        if (phase.compareTo(current) > 0) {
            jdbc.sql("UPDATE election SET phase = :phase WHERE election_id = :id")
                    .param("phase", phase.name())
                    .param("id", electionId)
                    .update();
        }
    }

    /** Opened elections whose SEAL is not on the bulletin board yet. */
    public List<StoredElection> findNotSealed() {
        return jdbc.sql("SELECT config, token_key, election_key, phase FROM election WHERE NOT sealed AND phase <> 'CONFIGURING'")
                .query(this::toElection)
                .list();
    }

    public void markSealed(String electionId) {
        jdbc.sql("UPDATE election SET sealed = TRUE WHERE election_id = :id").param("id", electionId).update();
    }

    /**
     * Lets only one replica at a time publish on the board, until the end of the
     * current transaction.
     *
     * @return false if the other replica is already publishing
     */
    public boolean tryLockPublishing() {
        return jdbc.sql("SELECT pg_try_advisory_xact_lock(:lock)")
                .param("lock", PUBLISHING_LOCK)
                .query(Boolean.class)
                .single();
    }

    private Optional<StoredElection> query(String sql, String electionId) {
        return jdbc.sql(sql).param("id", electionId).query(this::toElection).optional();
    }

    private StoredElection toElection(ResultSet row, int number) throws SQLException {
        return new StoredElection(
                json.readValue(row.getString("config"), ElectionConfig.class),
                row.getBytes("token_key"),
                toNumber(row.getBytes("election_key")),
                ElectionPhase.valueOf(row.getString("phase")));
    }

    private static byte[] toBytes(BigInteger key) {
        return key == null ? null : key.toByteArray();
    }

    private static BigInteger toNumber(byte[] key) {
        return key == null ? null : new BigInteger(key);
    }
}
