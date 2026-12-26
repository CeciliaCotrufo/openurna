package it.poliba.openurna.ballotbox.storage;

import it.poliba.openurna.ballotbox.SampleBallots;
import it.poliba.openurna.ballotbox.TestDatabase;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.IllegalPhaseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Import(TestDatabase.class)
class BallotRepositoryTest {

    private static final String ID = SampleBallots.CONFIG.electionId();

    @Autowired
    private BallotRepository ballots;
    @Autowired
    private ElectionRepository elections;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private TransactionTemplate transaction;

    @BeforeEach
    void openElection() {
        jdbc.sql("TRUNCATE election CASCADE").update();
        elections.save(new StoredElection(SampleBallots.CONFIG,
                SampleBallots.TOKEN_KEY.getPublic().getEncoded(), ElectionPhase.OPEN));
    }

    private int rows(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    @Test
    void ballotAndTokenAreSavedTogether() {
        EncryptedBallot ballot = SampleBallots.ballot();
        VotingToken token = SampleBallots.token();

        assertTrue(ballots.save(ballot, token));

        assertEquals(1, rows("spent_token"));
        assertArrayEquals(ballot.canonicalBytes(),
                jdbc.sql("SELECT content FROM ballot").query(byte[].class).single());
        assertArrayEquals(token.signature(),
                jdbc.sql("SELECT token_signature FROM ballot").query(byte[].class).single());
    }

    @Test
    void tokenIsNotSpentIfTheBallotCannotBeSaved() {
        jdbc.sql("ALTER TABLE ballot ADD CONSTRAINT broken CHECK (false)").update();
        try {
            assertThrows(DataAccessException.class,
                    () -> ballots.save(SampleBallots.ballot(), SampleBallots.token()));
        } finally {
            jdbc.sql("ALTER TABLE ballot DROP CONSTRAINT broken").update();
        }

        assertEquals(0, rows("spent_token"));
    }

    @Test
    void tokenCannotBeUsedForAnotherBallot() {
        EncryptedBallot first = SampleBallots.ballot();
        VotingToken token = SampleBallots.token();
        ballots.save(first, token);

        assertTrue(ballots.save(first, token));
        assertFalse(ballots.save(SampleBallots.ballot(), token));

        assertEquals(1, rows("ballot"));
        assertArrayEquals(first.canonicalBytes(),
                jdbc.sql("SELECT content FROM ballot").query(byte[].class).single());
    }

    @Test
    void simultaneousBallotsWithTheSameTokenCountOnce() throws Exception {
        VotingToken token = SampleBallots.token();
        List<Callable<Boolean>> requests = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            EncryptedBallot ballot = SampleBallots.ballot();
            requests.add(() -> ballots.save(ballot, token));
        }

        int accepted = 0;
        try (ExecutorService executor = Executors.newFixedThreadPool(requests.size())) {
            for (Future<Boolean> answer : executor.invokeAll(requests)) {
                accepted += answer.get() ? 1 : 0;
            }
        }

        assertEquals(1, accepted);
        assertEquals(1, rows("ballot"));
    }

    @Test
    void closedElectionRefusesBallots() {
        elections.advancePhase(ID, ElectionPhase.CLOSED);

        assertThrows(IllegalPhaseException.class,
                () -> ballots.save(SampleBallots.ballot(), SampleBallots.token()));
        assertEquals(0, rows("spent_token"));
    }

    @Test
    void closingWaitsForTheBallotsBeingSaved() throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> closing = transaction.execute(status -> {
                elections.findAndLockPhase(ID);
                Future<?> waiting = executor.submit(() -> elections.advancePhase(ID, ElectionPhase.CLOSED));
                assertThrows(TimeoutException.class, () -> waiting.get(500, TimeUnit.MILLISECONDS));
                assertTrue(ballots.save(SampleBallots.ballot(), SampleBallots.token()));
                return waiting;
            });
            closing.get(5, TimeUnit.SECONDS);
        }

        assertEquals(ElectionPhase.CLOSED, elections.find(ID).orElseThrow().phase());
        assertEquals(1, rows("ballot"));
    }
}
