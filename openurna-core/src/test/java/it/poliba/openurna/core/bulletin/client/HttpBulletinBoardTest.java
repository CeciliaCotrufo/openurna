package it.poliba.openurna.core.bulletin.client;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpBulletinBoardTest {

    private static final byte[] TOKEN_KEY = {1, 2, 3};

    private FakeBulletinBoard server;
    private HttpBulletinBoard board;

    @BeforeEach
    void start() throws IOException {
        server = new FakeBulletinBoard(0);
        board = HttpBulletinBoard.connect(server.address(), "");
    }

    @AfterEach
    void stop() {
        server.close();
    }

    private static ConfigPayload config(String electionId) {
        return new ConfigPayload(new ElectionConfig(electionId, "Consiglio di Dipartimento", List.of("DEI"),
                List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
                Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY"),
                TOKEN_KEY, null);
    }

    @Test
    void contentIsSentAsJson() {
        board.publish(EntryType.ISSUED_COUNT, new IssuedCountPayload("demo-2026", 7, false));

        FakeBulletinBoard.Received entry = server.entries.getFirst();
        assertEquals(EntryType.ISSUED_COUNT, entry.type());
        assertEquals("{\"electionId\":\"demo-2026\",\"count\":7,\"finalCount\":false}", new String(entry.json(), StandardCharsets.UTF_8));
        assertNull(entry.signature());
    }

    @Test
    void electionIsRebuiltFromTheBoard() {
        assertTrue(board.currentElection().isEmpty());

        board.publish(EntryType.CONFIG, config("demo-2026"));
        PublishedElection published = board.currentElection().orElseThrow();
        assertEquals(config("demo-2026").election(), published.config().election());
        assertArrayEquals(TOKEN_KEY, published.config().tokenKey());
        assertEquals(ElectionPhase.CONFIGURING, published.phase());

        board.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload("demo-2026", ElectionPhase.OPEN));
        assertEquals(ElectionPhase.OPEN, board.currentElection().orElseThrow().phase());
    }

    @Test
    void phaseOfThePreviousElectionIsIgnored() {
        board.publish(EntryType.CONFIG, config("first"));
        board.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload("first", ElectionPhase.PUBLISHED));
        board.publish(EntryType.CONFIG, config("second"));

        PublishedElection current = board.currentElection().orElseThrow();
        assertEquals("second", current.electionId());
        assertEquals(ElectionPhase.CONFIGURING, current.phase());
    }

    @Test
    void entriesAreReadPageByPage() {
        for (int count = 1; count <= 5; count++) {
            board.publish(EntryType.ISSUED_COUNT, new IssuedCountPayload("demo-2026", count, false));
        }

        List<BoardEntry> entries = board.entriesFrom(1);

        assertEquals(List.of(1L, 2L, 3L, 4L), entries.stream().map(BoardEntry::sequence).toList());
        assertEquals(5, entries.getLast().read(IssuedCountPayload.class).count());
        assertEquals("hash-4", board.latest(EntryType.ISSUED_COUNT).orElseThrow().hash());
        assertTrue(board.entriesFrom(5).isEmpty());
        assertTrue(board.latest(EntryType.SEAL).isEmpty());
        assertThrows(BulletinBoardException.class, () -> entries.getFirst().read(ConfigPayload.class));
    }

    @Test
    void refusalAndMissingAnswerAreDifferent() {
        server.refuseWith = 409;
        assertTrue(failure().isRefused());
        server.refuseWith = 503;
        assertFalse(failure().isRefused());
        server.close();
        assertFalse(failure().isRefused());
    }

    private BulletinBoardException failure() {
        return assertThrows(BulletinBoardException.class,
                () -> board.publish(EntryType.ISSUED_COUNT, new IssuedCountPayload("demo-2026", 1, false)));
    }

    @Test
    void senderSignsTheTypeAndTheContent() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(256);
        KeyPair key = generator.generateKeyPair();
        byte[] json = BulletinJson.write(new IssuedCountPayload("demo-2026", 7, false));

        String signature = SenderSignature.of(EntryType.ISSUED_COUNT, json, key.getPrivate());

        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(key.getPublic());
        verifier.update("ISSUED_COUNT\n{\"electionId\":\"demo-2026\",\"count\":7,\"finalCount\":false}".getBytes(StandardCharsets.UTF_8));
        assertTrue(verifier.verify(Base64.getDecoder().decode(signature)));
    }
}
