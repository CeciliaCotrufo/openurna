package it.poliba.openurna.core.crypto;

import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;
import static org.junit.jupiter.api.Assertions.*;

/** Three nodes generate a key together, and any two of them can decrypt. */
class KeyGenerationTest {

    private static final int THRESHOLD = 2;

    private static List<SecretPolynomial> nodes;
    private static List<List<BigInteger>> commitments;

    @BeforeAll
    static void generateKey() {
        nodes = IntStream.rangeClosed(1, 3).mapToObj(node -> SecretPolynomial.random(THRESHOLD)).toList();
        commitments = nodes.stream().map(SecretPolynomial::commitments).toList();
    }

    /** What the node computes from the shares received from everybody, itself included. */
    private static BigInteger secretShare(int index) {
        return KeyGeneration.secretShare(nodes.stream().map(node -> node.shareFor(index)).toList());
    }

    @Test
    void honestSharesAreAccepted() {
        for (int sender = 0; sender < 3; sender++) {
            assertTrue(KeyGeneration.areValidCommitments(commitments.get(sender), THRESHOLD));
            for (int receiver = 1; receiver <= 3; receiver++) {
                assertTrue(KeyGeneration.isValidShare(
                        nodes.get(sender).shareFor(receiver), receiver, commitments.get(sender)));
            }
        }
    }

    @Test
    void wrongSharesAreFound() {
        BigInteger share = nodes.get(0).shareFor(1);
        assertFalse(KeyGeneration.isValidShare(share.add(BigInteger.ONE).mod(Q), 1, commitments.get(0)));
        assertFalse(KeyGeneration.isValidShare(share.add(Q), 1, commitments.get(0)));
        assertFalse(KeyGeneration.isValidShare(share, 2, commitments.get(0)));
        assertFalse(KeyGeneration.isValidShare(share, 1, commitments.get(1)));
    }

    @Test
    void wrongCommitmentsAreFound() {
        assertFalse(KeyGeneration.areValidCommitments(commitments.get(0), THRESHOLD + 1));
        assertFalse(KeyGeneration.areValidCommitments(List.of(), THRESHOLD));
        assertFalse(KeyGeneration.areValidCommitments(List.of(G, P.subtract(G)), THRESHOLD));
    }

    @Test
    void verificationKeysMatchTheSecretShares() {
        for (int index = 1; index <= 3; index++) {
            assertEquals(G.modPow(secretShare(index), P), KeyGeneration.verificationKey(index, commitments));
        }
    }

    @Test
    void anyTwoNodesDecryptWithTheElectionKey() {
        EncryptedBallot ballot = new BallotEncryptor("demo", List.of("lista-1", "BLANK"),
                KeyGeneration.electionKey(commitments)).encrypt("lista-1", new byte[32]);
        ElGamalCiphertext vote = ballot.selections().getFirst().ciphertext();
        assertEquals(G, decrypt(vote, 1, 2));
        assertEquals(G, decrypt(vote, 1, 3));
        assertEquals(G, decrypt(vote, 3, 2));
    }

    /** Returns g^m from the partial decryptions of the nodes i and j. */
    private static BigInteger decrypt(ElGamalCiphertext vote, int i, int j) {
        BigInteger mask = partialValue(vote, i).modPow(lagrange(i, j), P)
                .multiply(partialValue(vote, j).modPow(lagrange(j, i), P)).mod(P);
        return vote.c2().multiply(mask.modInverse(P)).mod(P);
    }

    private static BigInteger partialValue(ElGamalCiphertext vote, int index) {
        Map<String, ElGamalCiphertext> totals = Map.of("lista-1", vote);
        PartialDecryptionPayload partial = PartialDecryptor.decrypt("demo", index, "seal", secretShare(index), totals);
        assertTrue(PartialDecryptionVerifier.isValid(
                partial, KeyGeneration.verificationKey(index, commitments), totals));
        return partial.shares().getFirst().partialValue();
    }

    private static BigInteger lagrange(int i, int j) {
        return BigInteger.valueOf(j).multiply(BigInteger.valueOf(j - i).modInverse(Q)).mod(Q);
    }

    @Test
    void everyNodeProvesThatItKnowsItsSecret() {
        SecretProof proof = nodes.getFirst().prove("demo", "attempt-1", 1);
        assertTrue(KeyGeneration.isValidProof(proof, "demo", "attempt-1", 1, commitments.get(0)));
        assertFalse(KeyGeneration.isValidProof(proof, "other", "attempt-1", 1, commitments.get(0)));
        assertFalse(KeyGeneration.isValidProof(proof, "demo", "attempt-2", 1, commitments.get(0)));
        assertFalse(KeyGeneration.isValidProof(proof, "demo", "attempt-1", 2, commitments.get(0)));
    }

    @Test
    void aCommitmentToAnUnknownSecretIsFound() {
        // The last node chooses its commitment so that the election key is g^2, which it can decrypt
        BigInteger others = commitments.get(0).getFirst().multiply(commitments.get(1).getFirst()).mod(P);
        BigInteger rogue = G.pow(2).multiply(others.modInverse(P)).mod(P);
        List<BigInteger> forged = List.of(rogue, commitments.get(2).getLast());
        assertEquals(G.pow(2).mod(P), KeyGeneration.electionKey(List.of(commitments.get(0), commitments.get(1), forged)));

        SecretProof proof = nodes.getLast().prove("demo", "attempt-1", 3);
        assertFalse(KeyGeneration.isValidProof(proof, "demo", "attempt-1", 3, forged));
    }

    @Test
    void theSecretIsNeverWrittenOrSent() {
        assertEquals("SecretPolynomial[...]", nodes.getFirst().toString());
        assertThrows(IllegalArgumentException.class, () -> nodes.getFirst().shareFor(0));
        assertThrows(IllegalArgumentException.class, () -> SecretPolynomial.random(0));
    }
}