package it.poliba.openurna.core.crypto;

import it.poliba.openurna.core.bulletin.payload.DecryptionShare;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;
import static org.junit.jupiter.api.Assertions.*;

/** Three nodes hold the points of the line secret + slope * x: two of them are enough to decrypt. */
class PartialDecryptionVerifierTest {

    private static final String ELECTION = "demo-2026";
    private static final String SEAL = "seal-hash";
    private static final List<String> OPTIONS = List.of("lista-1", "lista-2", "BLANK");
    private static final BigInteger SECRET = RandomExponent.next();
    private static final BigInteger SLOPE = RandomExponent.next();

    private static Map<String, ElGamalCiphertext> totals;

    /** Two votes for lista-1, one for lista-2 and no blank ballots. */
    @BeforeAll
    static void vote() {
        BallotEncryptor encryptor = new BallotEncryptor(ELECTION, OPTIONS, G.modPow(SECRET, P));
        totals = new LinkedHashMap<>();
        for (String choice : List.of("lista-1", "lista-2", "lista-1")) {
            for (EncryptedSelection selection : encryptor.encrypt(choice, new byte[32]).selections()) {
                totals.merge(selection.optionId(), selection.ciphertext(), (x, y) -> new ElGamalCiphertext(
                        x.c1().multiply(y.c1()).mod(P), x.c2().multiply(y.c2()).mod(P)));
            }
        }
    }

    private static BigInteger secretShare(int node) {
        return SECRET.add(SLOPE.multiply(BigInteger.valueOf(node))).mod(Q);
    }

    private static BigInteger verificationKey(int node) {
        return G.modPow(secretShare(node), P);
    }

    private static PartialDecryptionPayload decrypt(int node) {
        return PartialDecryptor.decrypt(ELECTION, node, SEAL, secretShare(node), totals);
    }

    private static boolean isValid(PartialDecryptionPayload partial) {
        return PartialDecryptionVerifier.isValid(partial, verificationKey(1), totals);
    }

    /** Partial decryption of node 1 with other shares. */
    private static PartialDecryptionPayload withShares(List<DecryptionShare> shares) {
        return new PartialDecryptionPayload(ELECTION, 1, SEAL, shares);
    }

    private static PartialDecryptionPayload withFirstValue(BigInteger partialValue) {
        List<DecryptionShare> shares = new ArrayList<>(decrypt(1).shares());
        DecryptionShare first = shares.getFirst();
        shares.set(0, new DecryptionShare(first.optionId(), partialValue,
                first.proofChallenge(), first.proofResponse()));
        return withShares(shares);
    }

    @Test
    void everyHonestNodeIsAccepted() {
        for (int node = 1; node <= 3; node++) {
            assertTrue(PartialDecryptionVerifier.isValid(decrypt(node), verificationKey(node), totals));
        }
    }

    @Test
    void twoNodesDecryptTheTotals() {
        List<DecryptionShare> first = decrypt(1).shares();
        List<DecryptionShare> second = decrypt(2).shares();
        List<Integer> expected = List.of(2, 1, 0);
        for (int i = 0; i < OPTIONS.size(); i++) {
            // Lagrange coefficients of the nodes 1 and 2: 2 and -1
            BigInteger mask = first.get(i).partialValue().pow(2)
                    .multiply(second.get(i).partialValue().modInverse(P)).mod(P);
            BigInteger power = totals.get(OPTIONS.get(i)).c2().multiply(mask.modInverse(P)).mod(P);
            assertEquals(G.modPow(BigInteger.valueOf(expected.get(i)), P), power);
        }
    }

    @Test
    void aWrongSecretShareIsFound() {
        assertFalse(isValid(PartialDecryptor.decrypt(ELECTION, 1, SEAL, secretShare(2), totals)));
    }

    @Test
    void changedValuesAreFound() {
        BigInteger right = decrypt(1).shares().getFirst().partialValue();
        assertFalse(isValid(withFirstValue(right.multiply(G).mod(P))));
        assertFalse(isValid(withFirstValue(P.subtract(right))));
        assertFalse(isValid(withFirstValue(BigInteger.ZERO)));
    }

    @Test
    void aProofIsValidOnlyForItsBoardAndNode() {
        List<DecryptionShare> shares = decrypt(1).shares();
        assertFalse(isValid(new PartialDecryptionPayload("other", 1, SEAL, shares)));
        assertFalse(isValid(new PartialDecryptionPayload(ELECTION, 2, SEAL, shares)));
        assertFalse(isValid(new PartialDecryptionPayload(ELECTION, 1, "other", shares)));
    }

    @Test
    void everyOptionIsNeededOnce() {
        List<DecryptionShare> shares = decrypt(1).shares();
        assertFalse(isValid(withShares(shares.subList(0, 2))));
        assertFalse(isValid(withShares(List.of(shares.get(0), shares.get(1), shares.get(1)))));
        assertFalse(isValid(withShares(List.of())));
    }

    @Test
    void anElectionWithoutVotesCanBeDecrypted() {
        ElGamalCiphertext noVotes = new ElGamalCiphertext(BigInteger.ONE, BigInteger.ONE);
        Map<String, ElGamalCiphertext> empty = Map.of("lista-1", noVotes, "BLANK", noVotes);
        PartialDecryptionPayload partial = PartialDecryptor.decrypt(ELECTION, 1, SEAL, secretShare(1), empty);
        assertTrue(PartialDecryptionVerifier.isValid(partial, verificationKey(1), empty));
        assertEquals(BigInteger.ONE, partial.shares().getFirst().partialValue());
    }
}