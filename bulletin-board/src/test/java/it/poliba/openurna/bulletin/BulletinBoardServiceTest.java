package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.BulletinEntry;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ResultPayload;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BinaryProof;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.crypto.SumProof;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.ElectionResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.ArrayList;
import javax.sql.DataSource;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class BulletinBoardServiceTest {

    private static final String ELECTION = "demo-2026";
    private static final BigInteger ONE = BigInteger.ONE;

    private BulletinBoardService board;

    @BeforeEach
    void emptyBoard() {
        DataSource database = TestDatabase.newBoard();
        EntryRepository repository = new EntryRepository(JdbcClient.create(database));
        board = new BulletinBoardService(repository, new EntryRules(repository),
                new TransactionTemplate(new DataSourceTransactionManager(database)),
                data -> new byte[] {1}, Clock.systemUTC());
    }

    private EntryRecord append(EntryType type, Object payload) {
        return board.append(type, BulletinJson.write(payload), "sender", "signature");
    }

    private void assertConflict(EntryType type, Object payload) {
        assertThrows(EntryConflictException.class, () -> append(type, payload));
    }

    private static ConfigPayload config(String electionId) {
        return new ConfigPayload(new ElectionConfig(electionId, "Consiglio DEI", List.of("DEI"),
                List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
                Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY"),
                new byte[] {1, 2, 3}, null);
    }

    private void phase(ElectionPhase phase) {
        append(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, phase));
    }

    /** Vote of the token with this number; another choice gives another receipt. */
    private static VotePayload vote(int token, int choice) {
        byte[] value = new byte[VotingToken.VALUE_BYTES];
        value[0] = (byte) token;
        EncryptedSelection selection = new EncryptedSelection("BLANK",
                new ElGamalCiphertext(ONE, GroupParameters.G), new BinaryProof(ONE, ONE, ONE, ONE));
        return new VotePayload(new EncryptedBallot(ELECTION, List.of(selection),
                new SumProof(ONE, BigInteger.valueOf(choice))),
                new VotingToken(value, new byte[VotingToken.SIGNATURE_BYTES]));
    }

    private void openElection() {
        append(EntryType.CONFIG, config(ELECTION));
        phase(ElectionPhase.OPEN);
    }

    private void sealElection() {
        phase(ElectionPhase.CLOSED);
        append(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, 5, true));
        append(EntryType.SEAL, new SealPayload(ELECTION, board.receiptHashes().size()));
    }

    @Test
    void entriesAreChained() {
        EntryRecord first = append(EntryType.CONFIG, config(ELECTION));
        EntryRecord second = append(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.OPEN));
        assertEquals(0, first.sequence());
        assertEquals(BulletinEntry.GENESIS_HASH, first.previousHash());
        assertEquals(1, second.sequence());
        assertEquals(first.hash(), second.previousHash());
        assertEquals(second, board.head().orElseThrow());
    }

    @Test
    void repeatedRequestReturnsTheSameEntry() {
        openElection();
        assertEquals(append(EntryType.VOTE, vote(1, 1)), append(EntryType.VOTE, vote(1, 1)));
        assertEquals(1, append(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.OPEN)).sequence());
        assertEquals(1, board.receiptHashes().size());
    }

    @Test
    void aTokenCannotVoteTwice() {
        openElection();
        append(EntryType.VOTE, vote(1, 1));
        assertConflict(EntryType.VOTE, vote(1, 2));
    }

    @Test
    void phasesOnlyMoveForward() {
        assertConflict(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.OPEN));
        append(EntryType.CONFIG, config(ELECTION));
        assertConflict(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.CLOSED));
        assertConflict(EntryType.PHASE_CHANGE, new PhaseChangePayload("other", ElectionPhase.OPEN));
        phase(ElectionPhase.OPEN);
        phase(ElectionPhase.CLOSED);
        assertConflict(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.TALLYING));
    }

    @Test
    void votesAreAcceptedUntilTheSeal() {
        append(EntryType.CONFIG, config(ELECTION));
        assertConflict(EntryType.VOTE, vote(1, 1));
        phase(ElectionPhase.OPEN);
        append(EntryType.VOTE, vote(1, 1));
        phase(ElectionPhase.CLOSED);
        append(EntryType.VOTE, vote(2, 1));
        append(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, 5, true));
        append(EntryType.SEAL, new SealPayload(ELECTION, 2));
        assertConflict(EntryType.VOTE, vote(3, 1));
    }

    @Test
    void sealWaitsForTheFinalCountAndChecksTheVotes() {
        openElection();
        append(EntryType.VOTE, vote(1, 1));
        append(EntryType.VOTE, vote(2, 1));
        append(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, 1, false));
        assertConflict(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, 1, true));
        phase(ElectionPhase.CLOSED);
        assertConflict(EntryType.SEAL, new SealPayload(ELECTION, 2));
        assertConflict(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, 0, true));
        append(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, 2, true));
        assertConflict(EntryType.SEAL, new SealPayload(ELECTION, 1));
        append(EntryType.SEAL, new SealPayload(ELECTION, 2));
        assertEquals(2, board.receiptHashes().size());
    }

    @Test
    void votesCannotBeMoreThanTheIssuedTokens() {
        openElection();
        append(EntryType.VOTE, vote(1, 1));
        append(EntryType.VOTE, vote(2, 1));
        phase(ElectionPhase.CLOSED);
        append(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, 1, true));
        assertConflict(EntryType.SEAL, new SealPayload(ELECTION, 2));
    }

    @Test
    void aNewElectionStartsOnlyWhenThePreviousIsPublished() {
        openElection();
        assertConflict(EntryType.CONFIG, config("second"));
        sealElection();
        phase(ElectionPhase.TALLYING);
        append(EntryType.RESULT, new ResultPayload(ELECTION,
                new ElectionResult(Map.of("lista-1", 0), Map.of(), 0, Map.of("lista-1", 0), List.of())));
        phase(ElectionPhase.PUBLISHED);
        append(EntryType.CONFIG, config("second"));
        assertConflict(EntryType.VOTE, vote(1, 1));
        append(EntryType.PHASE_CHANGE, new PhaseChangePayload("second", ElectionPhase.OPEN));
    }

    @Test
    void partialDecryptionsReferToTheSealedBoard() {
        openElection();
        sealElection();
        String sealHash = board.latest(EntryType.SEAL).orElseThrow().hash();
        PartialDecryptionPayload partial = new PartialDecryptionPayload(ELECTION, 1, sealHash, List.of());
        assertConflict(EntryType.PARTIAL_DECRYPTION, partial);
        phase(ElectionPhase.TALLYING);
        assertConflict(EntryType.PARTIAL_DECRYPTION, new PartialDecryptionPayload(ELECTION, 1, "other", List.of()));
        append(EntryType.PARTIAL_DECRYPTION, partial);
        // Same sender: a node cannot publish a second partial decryption
        assertConflict(EntryType.PARTIAL_DECRYPTION, new PartialDecryptionPayload(ELECTION, 2, sealHash, List.of()));
    }

    @Test
    void theObserversReceiveOnlyTheNewEntries() {
        List<EntryRecord> received = new ArrayList<>();
        EntryObserver broken = entry -> {
            throw new IllegalStateException("broken observer");
        };
        EntryObserver observer = received::add;
        board.attach(broken);
        board.attach(observer);
        openElection();
        append(EntryType.VOTE, vote(1, 1));
        append(EntryType.VOTE, vote(1, 1));
        assertConflict(EntryType.VOTE, vote(1, 2));
        assertEquals(board.page(0, 100), received);

        board.detach(observer);
        append(EntryType.VOTE, vote(2, 1));
        assertEquals(3, received.size());
    }

    @Test
    void wrongContentIsRefused() {
        byte[] notJson = "not json".getBytes(StandardCharsets.UTF_8);
        byte[] notUtf8 = {'"', (byte) 0xC3, '"'};
        assertThrows(InvalidEntryException.class, () -> board.append(EntryType.SEAL, notJson, "sender", "signature"));
        assertThrows(InvalidEntryException.class, () -> board.append(EntryType.SEAL, notUtf8, "sender", "signature"));
        assertTrue(board.head().isEmpty());
    }

    @Test
    void parallelRequestsCannotForkTheChain() {
        openElection();
        IntStream.rangeClosed(1, 30).parallel().forEach(token -> append(EntryType.VOTE, vote(token, 1)));

        List<EntryRecord> entries = board.page(0, 100);
        assertEquals(32, entries.size());
        for (int i = 1; i < entries.size(); i++) {
            assertEquals(entries.get(i - 1).hash(), entries.get(i).previousHash());
        }
    }
}