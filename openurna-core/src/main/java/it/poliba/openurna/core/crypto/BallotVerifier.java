package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.util.List;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/**
 * Checks that an encrypted ballot is well formed without decrypting it: every option
 * encrypts 0 or 1 and exactly one is chosen. Used by the ballot box, the nodes and the verifier.
 */
public final class BallotVerifier {

    private static final BigInteger G_INVERSE = G.modInverse(P);

    private BallotVerifier() {
    }

    /**
     * @param optionIds options of the election, in ballot paper order
     * @param publicKey public key h of the election
     */
    public static boolean isValid(EncryptedBallot ballot, String electionId, byte[] tokenValue,
                                  List<String> optionIds, BigInteger publicKey) {
        List<String> ballotOptions = ballot.selections().stream().map(EncryptedSelection::optionId).toList();
        if (!ballot.electionId().equals(electionId) || !ballotOptions.equals(optionIds)) {
            return false;
        }
        BigInteger product1 = BigInteger.ONE;
        BigInteger product2 = BigInteger.ONE;
        for (EncryptedSelection selection : ballot.selections()) {
            if (!isBinary(selection, electionId, tokenValue, publicKey)) {
                return false;
            }
            product1 = product1.multiply(selection.ciphertext().c1()).mod(P);
            product2 = product2.multiply(selection.ciphertext().c2()).mod(P);
        }
        return sumIsOne(ballot.sumProof(), product1, product2, electionId, tokenValue, publicKey);
    }

    private static boolean isBinary(EncryptedSelection selection, String electionId, byte[] tokenValue,
                                    BigInteger h) {
        if (!selection.ciphertext().isInSubgroup()) {
            return false;
        }
        BigInteger c1 = selection.ciphertext().c1();
        BigInteger c2 = selection.ciphertext().c2();
        BinaryProof proof = selection.proof();

        BigInteger a0 = commitment(G, proof.response0(), c1, proof.challenge0());
        BigInteger b0 = commitment(h, proof.response0(), c2, proof.challenge0());
        BigInteger a1 = commitment(G, proof.response1(), c1, proof.challenge1());
        BigInteger b1 = commitment(h, proof.response1(), c2.multiply(G_INVERSE).mod(P), proof.challenge1());

        BigInteger expected = ProofChallenges.binary(electionId, tokenValue, selection.optionId(),
                h, c1, c2, a0, b0, a1, b1);
        return expected.equals(proof.challenge0().add(proof.challenge1()).mod(Q));
    }

    private static boolean sumIsOne(SumProof proof, BigInteger product1, BigInteger product2,
                                    String electionId, byte[] tokenValue, BigInteger h) {
        BigInteger a = commitment(G, proof.response(), product1, proof.challenge());
        BigInteger b = commitment(h, proof.response(), product2.multiply(G_INVERSE).mod(P), proof.challenge());
        return ProofChallenges.sum(electionId, tokenValue, h, product1, product2, a, b).equals(proof.challenge());
    }

    /** base^response * element^challenge mod p */
    static BigInteger commitment(BigInteger base, BigInteger response, BigInteger element, BigInteger challenge) {
        return base.modPow(response, P).multiply(element.modPow(challenge, P)).mod(P);
    }
}
