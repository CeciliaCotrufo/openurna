package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.EntryFactory;
import it.poliba.openurna.core.bulletin.EntryReader;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.PayloadEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReplicaServiceTest {

    @TempDir
    Path folder;

    private final List<EntryRecord> board = new ArrayList<>();
    private boolean boardIsOn = true;
    private Optional<String> hashOfTheOtherNode = Optional.empty();

    private ReplicaService replica;

    @BeforeEach
    void boardWithThreeEntries() {
        publish("one");
        publish("two");
        publish("three");
        replica = startNode();
    }

    private ReplicaService startNode() {
        BoardSource source = from -> {
            if (!boardIsOn) {
                throw new UnreachableException("off", null);
            }
            return board.stream().filter(entry -> entry.sequence() >= from).limit(2).toList();
        };
        Peer other = new Peer() {
            @Override
            public String name() {
                return "scrutineer-2";
            }

            @Override
            public Optional<String> hashAt(long sequence) {
                return hashOfTheOtherNode;
            }
        };
        return new ReplicaService(new ReplicaStore(folder.resolve("entries.jsonl")),
                EntryReader::readWithoutSignatures, source, List.of(other));
    }

    private EntryRecord publish(String text) {
        EntryRecord entry = next(text, board);
        board.add(entry);
        return entry;
    }

    private static EntryRecord next(String text, List<EntryRecord> after) {
        return ((PayloadEntry) EntryFactory.forType(EntryType.PHASE_CHANGE, data -> new byte[] {1}, Clock.systemUTC())
                .create("\"" + text + "\"", "commission-panel", "", after.isEmpty() ? null : after.getLast())).toRecord();
    }

    @Test
    void theEntriesArriveOneAtATime() {
        board.forEach(replica::receive);
        replica.receive(board.getLast());
        assertEquals(board, replica.entries());
    }

    @Test
    void theMissingEntriesAreReadFromTheBoard() {
        replica.receive(board.getLast());
        assertEquals(board, replica.entries());

        publish("four");
        replica.verify();
        assertEquals(board, replica.entries());
        assertTrue(replica.status().problems().isEmpty());
    }

    @Test
    void theCopyIsStillThereAfterARestart() throws IOException {
        replica.verify();
        // The node stopped while it was writing the last line
        Files.writeString(folder.resolve("entries.jsonl"), "{\"type\":", StandardOpenOption.APPEND);
        ReplicaService restarted = startNode();
        assertEquals(board, restarted.entries());

        restarted.receive(publish("four"));
        assertEquals(board, startNode().entries());
    }

    @Test
    void aChangedEntryIsFound() {
        replica.verify();
        List<EntryRecord> original = List.copyOf(board);

        // Somebody rewrites the second entry and all the following ones, with correct hashes
        board.subList(1, 3).clear();
        publish("changed");
        publish("three");
        replica.verify();
        assertEquals(Set.of("bulletin-board"), replica.status().problems().keySet());
        assertTrue(replica.disagreesWithTheBoard());
        assertEquals(original, replica.entries());
    }

    @Test
    void aRemovedEntryIsFound() {
        replica.verify();
        board.removeLast();
        replica.verify();
        assertTrue(replica.disagreesWithTheBoard());
    }

    @Test
    void aWrongEntryIsRefused() {
        replica.verify();
        EntryRecord good = next("four", board);
        EntryRecord changed = new EntryRecord(good.type(), good.sequence(), good.previousHash(), good.timestamp(),
                "\"five\"", good.sender(), good.senderSignature(), good.hash(), good.signature());
        assertThrows(ReplicaException.class, () -> replica.receive(changed));
        assertThrows(ReplicaException.class, () -> replica.receive(next("fork", board.subList(0, 2))));
        assertEquals(3, replica.entries().size());
    }

    @Test
    void anotherNodeWithADifferentCopyIsReported() {
        hashOfTheOtherNode = Optional.of("another hash");
        replica.verify();
        assertEquals(Set.of("scrutineer-2"), replica.status().problems().keySet());
        assertFalse(replica.disagreesWithTheBoard());

        hashOfTheOtherNode = Optional.of(board.getLast().hash());
        replica.verify();
        assertTrue(replica.status().problems().isEmpty());
    }

    @Test
    void aBoardThatDoesNotAnswerIsNotATampering() {
        replica.verify();
        boardIsOn = false;
        replica.verify();
        assertTrue(replica.status().problems().isEmpty());
    }

    @Test
    void aLongBoardIsComparedInAFewChecks() {
        for (int i = 0; i < 1000; i++) {
            publish("entry " + i);
        }
        replica.verify();
        EntryRecord old = board.get(900);
        board.set(900, new EntryRecord(old.type(), old.sequence(), old.previousHash(), old.timestamp(),
                "\"changed\"", old.sender(), old.senderSignature(), old.hash(), old.signature()));
        int checks = 0;
        while (!replica.disagreesWithTheBoard()) {
            replica.verify();
            checks++;
        }
        assertTrue(checks <= 5);
    }

    @Test
    void aProblemStaysUntilTheWholeBoardIsEqualAgain() {
        for (int i = 0; i < 1000; i++) {
            publish("entry " + i);
        }
        replica.verify();
        EntryRecord original = board.get(900);
        board.set(900, changed(original));
        while (!replica.disagreesWithTheBoard()) {
            replica.verify();
        }
        for (int i = 0; i < 10; i++) {
            replica.verify();
            assertTrue(replica.disagreesWithTheBoard());
        }

        board.set(900, original);
        for (int i = 0; i < 5; i++) {
            replica.verify();
        }
        assertFalse(replica.disagreesWithTheBoard());
    }

    @Test
    void theVotesCannotBeMoreThanTheIssuedBallots() {
        publish(EntryType.ISSUED_COUNT, "{\"electionId\":\"demo\",\"count\":1,\"finalCount\":false}");
        publish(EntryType.VOTE, "{}");
        replica.verify();
        replica.verify();
        assertTrue(replica.status().problems().isEmpty());

        // The new number of ballots could still arrive
        publish(EntryType.VOTE, "{}");
        replica.verify();
        assertTrue(replica.status().problems().isEmpty());
        replica.verify();
        assertEquals(Set.of("ballot-box"), replica.status().problems().keySet());

        publish(EntryType.ISSUED_COUNT, "{\"electionId\":\"demo\",\"count\":2,\"finalCount\":false}");
        replica.verify();
        assertTrue(replica.status().problems().isEmpty());
    }

    @Test
    void aRemovedVoteIsFoundWhileTheOthersKeepArriving() {
        for (int checksBefore = 1; checksBefore <= 8; checksBefore++) {
            for (int removed : List.of(0, 250, 500, 999, -1)) {
                board.clear();
                publishMany(1000);
                replica = startEmptyNode();
                for (int i = 0; i < checksBefore; i++) {
                    replica.verify();
                    publishMany(50);
                }
                replica.verify();
                board.remove(removed < 0 ? board.size() - 2 : removed);

                int checks = 0;
                while (!replica.disagreesWithTheBoard() && checks < 20) {
                    publishMany(50);
                    replica.verify();
                    checks++;
                }
                assertTrue(checks <= 4, "entry " + removed + " found after " + checks + " checks");
            }
        }
    }

    private void publishMany(int count) {
        for (int i = 0; i < count; i++) {
            publish("entry " + i);
        }
    }

    private ReplicaService startEmptyNode() {
        try {
            Files.deleteIfExists(folder.resolve("entries.jsonl"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return startNode();
    }

    private static EntryRecord changed(EntryRecord entry) {
        return new EntryRecord(entry.type(), entry.sequence(), entry.previousHash(), entry.timestamp(),
                "\"changed\"", entry.sender(), entry.senderSignature(), entry.hash(), entry.signature());
    }

    private void publish(EntryType type, String json) {
        board.add(((PayloadEntry) EntryFactory.forType(type, data -> new byte[] {1}, Clock.systemUTC())
                .create(json, "sender", "", board.getLast())).toRecord());
    }
}
