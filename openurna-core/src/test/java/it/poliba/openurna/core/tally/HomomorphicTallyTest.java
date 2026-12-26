package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.bulletin.payload.DecryptionShare;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.crypto.BinaryProof;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.SumProof;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectoralList;
import org.junit.jupiter.api.Test;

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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Three scrutineers with the shares of a + b*x: two are enough to decrypt. */
class HomomorphicTallyTest {

    private static final ElectionConfig CONFIG = new ElectionConfig("demo-2026", "Consiglio DEI", List.of("DEI"),
            List.of(new ElectoralList("lista-1", "Lista A", List.of(new Candidate("candidato-1", "Mario Rossi"))),
                    new ElectoralList("lista-2", "Lista B", List.of())), 1,
            Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
    private static final BallotOption CANDIDATE = new BallotOption("lista-1", "candidato-1");
    private static final BallotOption LIST_1 = new BallotOption("lista-1", null);
    private static final BallotOption LIST_2 = new BallotOption("lista-2", null);

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final BigInteger SECRET = randomExponent();
    private static final BigInteger SLOPE = randomExponent();
    private static final BigInteger ELECTION_KEY = G.modPow(SECRET, P);

    private static BigInteger randomExponent() {
        return new BigInteger(255, RANDOM);
    }

    private static List<EncryptedBallot> encrypt(BallotOption... votes) {
        BinaryProof proof = new BinaryProof(ONE, ONE, ONE, ONE);
        return List.of(votes).stream().map(vote -> new EncryptedBallot("demo-2026",
                CONFIG.options().stream().map(option -> {
                    BigInteger r = randomExponent();
                    BigInteger mask = ELECTION_KEY.modPow(r, P);
                    return new EncryptedSelection(option.id(), new ElGamalCiphertext(G.modPow(r, P),
                            option.equals(vote) ? mask.multiply(G).mod(P) : mask), proof);
                }).toList(), new SumProof(ONE, ONE))).toList();
    }

    private static PartialDecryptionPayload partial(int scrutineer, BigInteger share, List<EncryptedBallot> ballots) {
        Map<String, ElGamalCiphertext> totals = HomomorphicTally.encryptedTotals(CONFIG, ballots);
        return new PartialDecryptionPayload("demo-2026", scrutineer, "hash", CONFIG.options().stream()
                .map(option -> new DecryptionShare(option.id(),
                        totals.containsKey(option.id()) ? totals.get(option.id()).c1().modPow(share, P) : ONE, ONE, ONE))
                .toList());
    }

    private static List<PartialDecryptionPayload> partials(List<EncryptedBallot> ballots, int... scrutineers) {
        return IntStream.of(scrutineers).mapToObj(index -> partial(index,
                SECRET.add(SLOPE.multiply(BigInteger.valueOf(index))).mod(Q), ballots)).toList();
    }

    @Test
    void anyTwoScrutineersGiveTheSameResult() {
        BallotOption[] votes = {CANDIDATE, LIST_1, LIST_2, BallotOption.BLANK, CANDIDATE};
        List<EncryptedBallot> ballots = encrypt(votes);
        ElectionResult expected = new CountingRuleRegistry().get("LIST_PLURALITY").tally(List.of(votes), CONFIG);

        assertEquals(expected, HomomorphicTally.count(CONFIG, ballots, partials(ballots, 1, 2)));
        assertEquals(expected, HomomorphicTally.count(CONFIG, ballots, partials(ballots, 3, 1)));
        assertEquals(expected, HomomorphicTally.count(CONFIG, ballots, partials(ballots, 1, 2, 3)));
    }

    @Test
    void electionWithoutVotesCanBeCounted() {
        ElectionResult result = HomomorphicTally.count(CONFIG, List.of(), partials(List.of(), 1, 2));

        assertEquals(Map.of("lista-1", 0, "lista-2", 0), result.votesByList());
        assertEquals(0, result.blankVotes());
    }

    @Test
    void oneScrutineerIsNotEnough() {
        List<EncryptedBallot> ballots = encrypt(LIST_1, LIST_2);

        assertThrows(IllegalArgumentException.class,
                () -> HomomorphicTally.count(CONFIG, ballots, partials(ballots, 2)));
    }

    @Test
    void wrongOrRepeatedShareIsFound() {
        List<EncryptedBallot> ballots = encrypt(LIST_1, LIST_2);
        List<PartialDecryptionPayload> wrong = new ArrayList<>(partials(ballots, 1, 2));
        wrong.set(1, partial(2, randomExponent(), ballots));

        assertThrows(IllegalArgumentException.class, () -> HomomorphicTally.count(CONFIG, ballots, wrong));
        assertThrows(IllegalArgumentException.class,
                () -> HomomorphicTally.count(CONFIG, ballots, partials(ballots, 1, 1)));
    }

    @Test
    void otherBallotsCannotBeDecrypted() {
        List<EncryptedBallot> ballots = encrypt(LIST_1, LIST_2);
        List<EncryptedBallot> others = encrypt(LIST_1, LIST_1);

        assertThrows(IllegalArgumentException.class,
                () -> HomomorphicTally.count(CONFIG, others, partials(ballots, 1, 2)));
    }
}
