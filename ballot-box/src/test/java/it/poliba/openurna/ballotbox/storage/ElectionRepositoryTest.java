package it.poliba.openurna.ballotbox.storage;

import it.poliba.openurna.ballotbox.SampleBallots;
import it.poliba.openurna.ballotbox.TestDatabase;
import it.poliba.openurna.core.election.ElectionPhase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Import(TestDatabase.class)
class ElectionRepositoryTest {

    private static final String ID = SampleBallots.CONFIG.electionId();

    @Autowired
    private ElectionRepository elections;
    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void saveElection() {
        jdbc.sql("TRUNCATE election CASCADE").update();
        elections.save(election(ElectionPhase.CONFIGURING));
    }

    private static StoredElection election(ElectionPhase phase) {
        return new StoredElection(SampleBallots.CONFIG, new byte[] {1, 2, 3}, null, phase);
    }

    @Test
    void electionIsReadAsItWasSaved() {
        StoredElection saved = elections.find(ID).orElseThrow();

        assertEquals(SampleBallots.CONFIG, saved.config());
        assertArrayEquals(new byte[] {1, 2, 3}, saved.tokenKey());
        assertNull(saved.electionKey());
        assertEquals(ElectionPhase.CONFIGURING, saved.phase());
        assertTrue(elections.find("other").isEmpty());
    }

    @Test
    void savedElectionIsNotOverwritten() {
        elections.save(election(ElectionPhase.OPEN));

        assertEquals(ElectionPhase.CONFIGURING, elections.find(ID).orElseThrow().phase());
    }

    @Test
    void phaseOnlyMovesForward() {
        elections.advancePhase(ID, ElectionPhase.CLOSED);
        elections.advancePhase(ID, ElectionPhase.OPEN);

        assertEquals(ElectionPhase.CLOSED, elections.find(ID).orElseThrow().phase());
        assertThrows(IllegalArgumentException.class, () -> elections.advancePhase("other", ElectionPhase.OPEN));
    }
}
