package it.poliba.openurna.ballotbox.storage;

import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Elections known by the ballot box, copied from the bulletin board into
 * ballot-db so that every replica sees the same phase.
 */
@Repository
public class ElectionRepository {

    private static final String SELECT = "SELECT config, token_key, phase FROM election WHERE election_id = :id";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public ElectionRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Saves a new election. An election already saved is not modified. */
    public void save(StoredElection election) {
        jdbc.sql("""
                INSERT INTO election (election_id, config, token_key, phase)
                VALUES (:id, :config, :key, :phase)
                ON CONFLICT (election_id) DO NOTHING
                """)
                .param("id", election.config().electionId())
                .param("config", json.writeValueAsString(election.config()))
                .param("key", election.tokenKey())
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

    private Optional<StoredElection> query(String sql, String electionId) {
        return jdbc.sql(sql).param("id", electionId).query(this::toElection).optional();
    }

    private StoredElection toElection(ResultSet row, int number) throws SQLException {
        return new StoredElection(
                json.readValue(row.getString("config"), ElectionConfig.class),
                row.getBytes("token_key"),
                ElectionPhase.valueOf(row.getString("phase")));
    }
}
