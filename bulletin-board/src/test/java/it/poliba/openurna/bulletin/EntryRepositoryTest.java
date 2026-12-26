package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EntryRepositoryTest {

    private static final Instant TIME = Instant.parse("2027-03-01T08:00:00.123Z");

    private JdbcClient jdbc;
    private EntryRepository repository;

    @BeforeEach
    void emptyBoard() {
        jdbc = JdbcClient.create(TestDatabase.newBoard());
        repository = new EntryRepository(jdbc);
    }

    private static EntryRecord entry(EntryType type, long sequence, String json) {
        return new EntryRecord(type, sequence, "hash-" + (sequence - 1), TIME, json,
                "sender", "sender-signature", "hash-" + sequence, "signature");
    }

    @Test
    void emptyBoardHasNoEntries() {
        assertTrue(repository.last().isEmpty());
        assertTrue(repository.latest(EntryType.CONFIG).isEmpty());
        assertTrue(repository.page(0, 100).isEmpty());
        assertTrue(repository.receiptHashes().isEmpty());
    }

    @Test
    void entriesAreReadBackUnchanged() {
        EntryRecord config = entry(EntryType.CONFIG, 0, "{\"title\":\"Città, però\"}");
        repository.insert(config, "e1", null, null);
        assertEquals(config, repository.last().orElseThrow());
        assertEquals(config, repository.withSameContent(EntryType.CONFIG, config.payloadJson()).orElseThrow());
        assertTrue(repository.withSameContent(EntryType.SEAL, config.payloadJson()).isEmpty());
    }

    @Test
    void pagesFollowTheSequence() {
        for (int i = 0; i < 5; i++) {
            repository.insert(entry(EntryType.ISSUED_COUNT, i, "{\"count\":" + i + "}"), "e1", null, null);
        }
        assertEquals(List.of(1L, 2L), repository.page(1, 2).stream().map(EntryRecord::sequence).toList());
        assertEquals(4, repository.latest(EntryType.ISSUED_COUNT).orElseThrow().sequence());
        assertTrue(repository.page(5, 100).isEmpty());
    }

    @Test
    void aTokenVotesOnlyOnce() {
        repository.insert(entry(EntryType.VOTE, 0, "{\"ballot\":1}"), "e1", "token", "receipt");
        assertEquals(0, repository.voteWithToken("token").orElseThrow().sequence());
        assertEquals(List.of("receipt"), repository.receiptHashes());
        assertEquals(1, repository.countVotes("e1"));
        assertEquals(0, repository.countVotes("e2"));
        assertThrows(RuntimeException.class,
                () -> repository.insert(entry(EntryType.VOTE, 1, "{\"ballot\":2}"), "e1", "token", "other"));
    }

    @Test
    void entriesCannotBeChangedOrDeleted() {
        repository.insert(entry(EntryType.CONFIG, 0, "{}"), "e1", null, null);
        assertThrows(RuntimeException.class, () -> jdbc.sql("UPDATE entry SET sender = 'other'").update());
        assertThrows(RuntimeException.class, () -> jdbc.sql("DELETE FROM entry").update());
        assertEquals("sender", repository.last().orElseThrow().sender());
    }
}