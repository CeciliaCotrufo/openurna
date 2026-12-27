package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BoardEntry;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.bulletin.payload.DkgMessage;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import java.math.BigInteger;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Three nodes in the same process, connected without the network. */
class DkgServiceTest {

    /** Sends the messages directly to the service of the receiver, as the controller does. */
    private record LocalNode(int index, DkgServiceTest test) implements OtherNode {

        @Override
        public boolean deliver(DkgMessage message) {
            try {
                test.nodes.get(index - 1).receive(test.network.apply(message));
                return true;
            } catch (DkgException e) {
                if (e.status() == HttpStatus.NOT_FOUND) {
                    return false;
                }
                throw e;
            }
        }
    }

    /** A board without elections. */
    private static final BulletinBoard EMPTY_BOARD = new BulletinBoard() {
        @Override
        public void publishJson(EntryType type, byte[] json) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<PublishedElection> currentElection() {
            return Optional.empty();
        }

        @Override
        public Optional<BoardEntry> latest(EntryType type) {
            return Optional.empty();
        }

        @Override
        public List<BoardEntry> entriesFrom(long sequence) {
            return List.of();
        }
    };

    @TempDir
    Path folder;

    private final List<DkgService> nodes = new ArrayList<>();
    private final List<KeyShareStore> stores = new ArrayList<>();
    private UnaryOperator<DkgMessage> network = UnaryOperator.identity();

    @BeforeEach
    void createTheNodes() {
        for (int index = 1; index <= 3; index++) {
            List<OtherNode> others = new ArrayList<>();
            for (int other = 1; other <= 3; other++) {
                if (other != index) {
                    others.add(new LocalNode(other, this));
                }
            }
            KeyShareStore store = new KeyShareStore(folder.resolve("node-" + index), "password-" + index);
            stores.add(store);
            nodes.add(new DkgService(index, others, store, EMPTY_BOARD, Duration.ofSeconds(5)));
        }
    }

    @Test
    void theNodesCreateTheKeyTogether() throws InterruptedException {
        startAll("attempt-1");
        assertEquals(List.of(DkgStatus.COMPLETED, DkgStatus.COMPLETED, DkgStatus.COMPLETED), results());

        assertTrue(keys().areConsistent());
        for (KeyShareStore store : stores) {
            KeyShare share = store.load("demo");
            assertEquals(share.publicData().verificationKey(), G.modPow(share.secretShare(), P));
        }
    }

    @Test
    void aWrongShareStopsTheGenerationAndANewAttemptWorks() throws InterruptedException {
        network = message -> message.scrutineerIndex() == 3 ? withWrongShare(message) : message;
        startAll("attempt-1");
        assertFalse(results().contains(DkgStatus.COMPLETED));
        assertTrue(nodes.getFirst().publicData("demo").isEmpty());

        network = UnaryOperator.identity();
        startAll("attempt-2");
        assertEquals(List.of(DkgStatus.COMPLETED, DkgStatus.COMPLETED, DkgStatus.COMPLETED), results());
        assertTrue(keys().areConsistent());
    }

    @Test
    void aNewAttemptReplacesTheKey() throws InterruptedException {
        startAll("attempt-1");
        results();
        BigInteger first = keys().electionKey();
        startAll("attempt-1");
        assertEquals(first, keys().electionKey());

        startAll("attempt-2");
        results();
        assertFalse(first.equals(keys().electionKey()));
    }

    @Test
    void onlyOneAttemptAtATime() throws InterruptedException {
        nodes.getFirst().start(request("attempt-1"));
        nodes.getFirst().start(request("attempt-1"));
        assertEquals(HttpStatus.CONFLICT, refusal(() -> nodes.getFirst().start(request("attempt-2"))));

        // The other nodes never start
        assertEquals(DkgStatus.FAILED, result(nodes.getFirst()));
        assertEquals(DkgStatus.NOT_STARTED, nodes.getLast().status("demo"));
    }

    @Test
    void aLowerThresholdIsRefused() {
        assertEquals(HttpStatus.BAD_REQUEST,
                refusal(() -> nodes.getFirst().start(new DkgRequest("demo", 1, "attempt-1"))));
    }

    @Test
    void theKeyIsStillThereAfterARestart() throws InterruptedException {
        startAll("attempt-1");
        results();
        DkgService restarted = new DkgService(1, List.of(), stores.getFirst(), EMPTY_BOARD, Duration.ofSeconds(5));
        assertEquals(DkgStatus.COMPLETED, restarted.status("demo"));
        assertEquals(nodes.getFirst().publicData("demo"), restarted.publicData("demo"));
    }

    private void startAll(String attemptId) {
        nodes.forEach(node -> node.start(request(attemptId)));
    }

    private static DkgRequest request(String attemptId) {
        return new DkgRequest("demo", 2, attemptId);
    }

    private List<DkgStatus> results() throws InterruptedException {
        List<DkgStatus> results = new ArrayList<>();
        for (DkgService node : nodes) {
            results.add(result(node));
        }
        return results;
    }

    private static DkgStatus result(DkgService node) throws InterruptedException {
        while (node.status("demo") == DkgStatus.RUNNING) {
            Thread.sleep(50);
        }
        return node.status("demo");
    }

    private ElectionKeys keys() {
        List<DkgPublicPayload> answers = nodes.stream().map(node -> node.publicData("demo").orElseThrow()).toList();
        return new ElectionKeys(answers.getFirst().electionKey(), 2, answers.stream()
                .map(key -> new ScrutineerKey(key.scrutineerIndex(), key.verificationKey(), key.commitments(), null))
                .toList());
    }

    private static HttpStatus refusal(Runnable request) {
        return assertThrows(DkgException.class, request::run).status();
    }

    private static DkgMessage withWrongShare(DkgMessage message) {
        return new DkgMessage(message.electionId(), message.attemptId(), message.scrutineerIndex(),
                message.commitments(), message.proof(), message.share().xor(BigInteger.ONE));
    }
}