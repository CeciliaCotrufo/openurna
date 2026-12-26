package it.poliba.openurna.commission.tally;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.DecryptionShare;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BinaryProof;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.SumProof;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.HomomorphicTally;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;
import static java.math.BigInteger.ONE;

/** Writes on a board the votes and the partial decryptions of a small election: 2 scrutineers of 3. */
final class SampleTally {

    static final String ELECTION = "demo-2026";
    static final ElectionConfig CONFIG = new ElectionConfig(ELECTION, "Consiglio DEI", List.of("DEI"),
            List.of(new ElectoralList("lista-1", "Lista A", List.of(new Candidate("candidato-1", "Mario Rossi"))),
                    new ElectoralList("lista-2", "Lista B", List.of())), 1,
            Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_WITH_PREFERENCE");

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final BigInteger SECRET = randomExponent();
    private static final BigInteger SLOPE = randomExponent();
    private static final BigInteger ELECTION_KEY = G.modPow(SECRET, P);

    private final FakeBoard board;
    private final List<EncryptedBallot> ballots = new ArrayList<>();

    SampleTally(FakeBoard board) {
        this.board = board;
    }

    private static BigInteger randomExponent() {
        return new BigInteger(255, RANDOM);
    }

    static BigInteger share(int scrutineer) {
        return SECRET.add(SLOPE.multiply(BigInteger.valueOf(scrutineer))).mod(Q);
    }

    /** Two votes for the candidate, one for the other list and a blank ballot; then the seal. */
    void voteAndSeal(int declaredVotes) {
        BallotOption candidate = new BallotOption("lista-1", "candidato-1");
        voteAndSeal(declaredVotes, candidate, new BallotOption("lista-2", null), BallotOption.BLANK, candidate);
    }

    void voteAndSeal(int declaredVotes, BallotOption... votes) {
        ElectionKeys keys = new ElectionKeys(ELECTION_KEY, 2, IntStream.rangeClosed(1, 3)
                .mapToObj(i -> new ScrutineerKey(i, G.modPow(share(i), P), List.of(), null)).toList());
        board.publish(EntryType.CONFIG, ConfigPayload.complete(CONFIG, new byte[0], keys, null));
        changePhase(ElectionPhase.OPEN);
        for (BallotOption vote : votes) {
            EncryptedBallot ballot = encrypt(vote);
            ballots.add(ballot);
            byte[] token = new byte[VotingToken.VALUE_BYTES];
            RANDOM.nextBytes(token);
            board.add(EntryType.VOTE, new VotePayload(ballot, new VotingToken(token, new byte[384])), "ballot-box-1");
        }
        changePhase(ElectionPhase.CLOSED);
        board.add(EntryType.SEAL, new SealPayload(ELECTION, declaredVotes), "ballot-box-1");
    }

    void changePhase(ElectionPhase phase) {
        board.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, phase));
    }

    String sealHash() {
        return board.latest(EntryType.SEAL).orElseThrow().hash();
    }

    void decrypt(int... scrutineers) {
        for (int scrutineer : scrutineers) {
            decrypt(scrutineer, "scrutineer-" + scrutineer, sealHash(), share(scrutineer));
        }
    }

    void decrypt(int scrutineer, String sender, String sealHash, BigInteger share) {
        Map<String, ElGamalCiphertext> totals = HomomorphicTally.encryptedTotals(CONFIG, ballots);
        board.add(EntryType.PARTIAL_DECRYPTION, new PartialDecryptionPayload(ELECTION, scrutineer, sealHash,
                CONFIG.options().stream().map(option -> new DecryptionShare(option.id(),
                        totals.get(option.id()).c1().modPow(share, P), ONE, ONE)).toList()), sender);
    }

    private static EncryptedBallot encrypt(BallotOption vote) {
        return new EncryptedBallot(ELECTION, CONFIG.options().stream().map(option -> {
            BigInteger r = randomExponent();
            BigInteger mask = ELECTION_KEY.modPow(r, P);
            return new EncryptedSelection(option.id(), new ElGamalCiphertext(G.modPow(r, P),
                    option.equals(vote) ? mask.multiply(G).mod(P) : mask), new BinaryProof(ONE, ONE, ONE, ONE));
        }).toList(), new SumProof(ONE, ONE));
    }
}
