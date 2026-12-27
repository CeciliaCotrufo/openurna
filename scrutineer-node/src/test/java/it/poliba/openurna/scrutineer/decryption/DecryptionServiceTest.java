package it.poliba.openurna.scrutineer.decryption;

import it.poliba.openurna.core.bulletin.EntryFactory;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.PayloadEntry;
import it.poliba.openurna.core.bulletin.client.BoardEntry;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BallotEncryptor;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.KeyGeneration;
import it.poliba.openurna.core.crypto.SecretPolynomial;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.ElectionResult;
import it.poliba.openurna.core.tally.HomomorphicTally;
import it.poliba.openurna.scrutineer.dkg.KeyShare;
import it.poliba.openurna.scrutineer.replica.BoardCopy;
import it.poliba.openurna.scrutineer.replica.ReplicaStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A whole election with three nodes that share the same board, without the network. */
class DecryptionServiceTest {

    private static final ElectionConfig ELECTION = new ElectionConfig("demo", "Consiglio DEI", List.of("DEI"),
            List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
            Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
    private static final List<String> OPTIONS = ELECTION.options().stream().map(BallotOption::id).toList();
    private static final List<KeyShare> KEYS = createKeys();

    private final List<EntryRecord> board = new ArrayList<>();
    private boolean boardWasChanged;
    private boolean tokensAreValid = true;
    private List<DecryptionService> nodes;

    private static List<KeyShare> createKeys() {
        List<SecretPolynomial> secrets = List.of(
                SecretPolynomial.random(2), SecretPolynomial.random(2), SecretPolynomial.random(2));
        List<List<BigInteger>> commitments = secrets.stream().map(SecretPolynomial::commitments).toList();
        return IntStream.rangeClosed(1, 3).mapToObj(index -> new KeyShare(
                new DkgPublicPayload("demo", 2, index, KeyGeneration.electionKey(commitments),
                        KeyGeneration.verificationKey(index, commitments), commitments.get(index - 1)),
                KeyGeneration.secretShare(secrets.stream().map(secret -> secret.shareFor(index)).toList()))).toList();
    }

    private static ElectionKeys publicKeys() {
        return new ElectionKeys(KEYS.getFirst().publicData().electionKey(), 2, KEYS.stream()
                .map(KeyShare::publicData)
                .map(key -> new ScrutineerKey(key.scrutineerIndex(), key.verificationKey(), key.commitments(), null))
                .toList());
    }

    private class LocalBoard implements BulletinBoard, BoardCopy {

        private final int scrutineer;

        LocalBoard(int scrutineer) {
            this.scrutineer = scrutineer;
        }

        @Override
        public void publishJson(EntryType type, byte[] json) {
            append(type, json, "scrutineer-" + scrutineer);
        }

        @Override
        public Optional<PublishedElection> currentElection() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<BoardEntry> latest(EntryType type) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BoardEntry> entriesFrom(long sequence) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<EntryRecord> entries() {
            return List.copyOf(board);
        }

        @Override
        public void verify() {
            // The copy and the board are the same list
        }

        @Override
        public boolean disagreesWithTheBoard() {
            return boardWasChanged;
        }

        @Override
        public ReplicaStatus status() {
            return new ReplicaStatus(board.size(), null, null, Map.of());
        }
    }

    @BeforeEach
    void startTheNodes() {
        nodes = IntStream.rangeClosed(1, 3).mapToObj(index -> {
            LocalBoard local = new LocalBoard(index);
            return new DecryptionService(index, local,
                    id -> Optional.of(KEYS.get(index - 1)).filter(key -> id.equals(key.publicData().electionId())),
                    local, (token, key) -> tokensAreValid);
        }).toList();
    }

    private void append(EntryType type, byte[] json, String sender) {
        board.add(((PayloadEntry) EntryFactory.forType(type, data -> new byte[] {1}, Clock.systemUTC())
                .create(new String(json, StandardCharsets.UTF_8), sender, "",
                        board.isEmpty() ? null : board.getLast())).toRecord());
    }

    private void append(EntryType type, Object payload) {
        append(type, BulletinJson.write(payload), "sender");
    }

    private void phase(ElectionPhase phase) {
        append(EntryType.PHASE_CHANGE, new PhaseChangePayload("demo", phase));
    }

    private void configure(ElectionKeys keys) {
        append(EntryType.CONFIG, ConfigPayload.complete(ELECTION, new byte[] {1}, keys, null));
    }

    private EncryptedBallot vote(int token, String option) {
        byte[] value = new byte[VotingToken.VALUE_BYTES];
        value[0] = (byte) token;
        EncryptedBallot ballot = new BallotEncryptor("demo", OPTIONS, publicKeys().electionKey())
                .encrypt(option, value);
        append(EntryType.VOTE, new VotePayload(ballot, new VotingToken(value, new byte[VotingToken.SIGNATURE_BYTES])));
        return ballot;
    }

    private List<EncryptedBallot> electionWithThreeVotes(int declaredVotes) {
        configure(publicKeys());
        phase(ElectionPhase.OPEN);
        List<EncryptedBallot> ballots = List.of(vote(1, "lista-1"), vote(2, "lista-1"), vote(3, "BLANK"));
        phase(ElectionPhase.CLOSED);
        append(EntryType.SEAL, new SealPayload("demo", declaredVotes));
        return ballots;
    }

    private static NodeOverview confirm(DecryptionService node) throws InterruptedException {
        node.confirm("demo");
        while (node.overview().working()) {
            Thread.sleep(20);
        }
        return node.overview();
    }

    private static void assertRefused(DecryptionService node, String reason) throws InterruptedException {
        NodeOverview overview = confirm(node);
        assertEquals(DecryptionStatus.WAITING_CONFIRMATION, overview.decryption());
        assertTrue(overview.problem().contains(reason), overview.problem());
    }

    @Test
    void twoNodesDecryptTheTotals() throws InterruptedException {
        List<EncryptedBallot> ballots = electionWithThreeVotes(3);
        DecryptionService first = nodes.getFirst();
        assertEquals(DecryptionStatus.NOT_READY, first.status("demo"));
        assertEquals(board.getLast().hash(), first.seal("demo").orElseThrow().sealHash());
        assertThrows(DecryptionException.class, () -> first.confirm("demo"));

        phase(ElectionPhase.TALLYING);
        assertEquals(DecryptionStatus.WAITING_CONFIRMATION, first.status("demo"));
        assertEquals(DecryptionStatus.PUBLISHED, confirm(first).decryption());
        assertEquals(DecryptionStatus.WAITING_CONFIRMATION, nodes.getLast().status("demo"));
        assertEquals(DecryptionStatus.PUBLISHED, confirm(nodes.getLast()).decryption());

        List<PartialDecryptionPayload> partials = board.stream()
                .filter(entry -> entry.type() == EntryType.PARTIAL_DECRYPTION)
                .map(entry -> ElectionCopy.read(entry, PartialDecryptionPayload.class))
                .toList();
        ElectionResult result = HomomorphicTally.count(ELECTION, ballots, partials);
        assertEquals(1, result.blankVotes());
        assertThrows(DecryptionException.class, () -> first.confirm("demo"));
    }

    @Test
    void aBoardDifferentFromTheCopyIsNotDecrypted() throws InterruptedException {
        electionWithThreeVotes(3);
        phase(ElectionPhase.TALLYING);
        boardWasChanged = true;
        assertRefused(nodes.getFirst(), "bacheca");
    }

    @Test
    void wrongVotesAreNotDecrypted() throws InterruptedException {
        electionWithThreeVotes(4);
        phase(ElectionPhase.TALLYING);
        assertRefused(nodes.getFirst(), "dichiarati 4");

        board.clear();
        electionWithThreeVotes(3);
        phase(ElectionPhase.TALLYING);
        tokensAreValid = false;
        assertRefused(nodes.getFirst(), "voto non valido");
    }

    @Test
    void aRepeatedTokenIsNotDecrypted() throws InterruptedException {
        configure(publicKeys());
        phase(ElectionPhase.OPEN);
        vote(1, "BLANK");
        vote(1, "BLANK");
        phase(ElectionPhase.CLOSED);
        append(EntryType.SEAL, new SealPayload("demo", 2));
        phase(ElectionPhase.TALLYING);
        assertRefused(nodes.getFirst(), "ripetuto");
    }

    @Test
    void keysChangedByThePanelAreReportedImmediately() {
        ElectionKeys keys = publicKeys();
        ElectionKeys changed = new ElectionKeys(BigInteger.ONE, 2, keys.scrutineers());
        configure(changed);
        nodes.getFirst().checkPublishedKeys();
        assertTrue(nodes.getFirst().overview().problem().contains("chiavi"));
    }

    @Test
    void anEmptyBoardHasNothingToDecrypt() {
        nodes.getFirst().checkPublishedKeys();
        assertEquals(DecryptionStatus.NOT_READY, nodes.getFirst().overview().decryption());
        assertTrue(nodes.getFirst().seal("demo").isEmpty());
    }

    @Test
    void onlyTheRightPasswordIsAccepted() throws InterruptedException {
        ScrutineerPassword password = new ScrutineerPassword("secret");
        assertTrue(password.matches("secret"));
        assertFalse(password.matches("other"));
        assertFalse(password.matches(null));
        assertThrows(IllegalArgumentException.class, () -> new ScrutineerPassword(" "));
    }
}
