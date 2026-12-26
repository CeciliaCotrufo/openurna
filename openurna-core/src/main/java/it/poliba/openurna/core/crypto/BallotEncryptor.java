package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/**
 * Java version of the encryption done by the voter's browser. Used by tests and demos:
 * in a real election the vote is encrypted in JavaScript and never reaches a server in clear.
 */
public final class BallotEncryptor {

    private static final BigInteger G_INVERSE = G.modInverse(P);

    private final SecureRandom random = new SecureRandom();
    private final String electionId;
    private final List<String> optionIds;
    private final BigInteger h;

    /**
     * @param optionIds options of the election, in ballot paper order
     * @param publicKey public key h of the election
     */
    public BallotEncryptor(String electionId, List<String> optionIds, BigInteger publicKey) {
        this.electionId = electionId;
        this.optionIds = List.copyOf(optionIds);
        this.h = publicKey;
    }

    public EncryptedBallot encrypt(String chosenOption, byte[] tokenValue) {
        if (!optionIds.contains(chosenOption)) {
            throw new IllegalArgumentException("Unknown option " + chosenOption);
        }
        List<EncryptedSelection> selections = new ArrayList<>();
        BigInteger randomnessSum = BigInteger.ZERO;
        BigInteger product1 = BigInteger.ONE;
        BigInteger product2 = BigInteger.ONE;
        for (String optionId : optionIds) {
            boolean chosen = optionId.equals(chosenOption);
            BigInteger r = randomExponent();
            BigInteger c1 = G.modPow(r, P);
            BigInteger c2 = h.modPow(r, P);
            if (chosen) {
                c2 = c2.multiply(G).mod(P);
            }
            selections.add(new EncryptedSelection(optionId, new ElGamalCiphertext(c1, c2),
                    proveBinary(chosen, r, c1, c2, optionId, tokenValue)));
            randomnessSum = randomnessSum.add(r).mod(Q);
            product1 = product1.multiply(c1).mod(P);
            product2 = product2.multiply(c2).mod(P);
        }
        return new EncryptedBallot(electionId, selections,
                proveSum(randomnessSum, product1, product2, tokenValue));
    }

    /** Real proof for the encrypted value, simulated proof for the other one. */
    private BinaryProof proveBinary(boolean chosen, BigInteger r, BigInteger c1, BigInteger c2,
                                    String optionId, byte[] tokenValue) {
        BigInteger u = randomExponent();
        BigInteger realA = G.modPow(u, P);
        BigInteger realB = h.modPow(u, P);

        BigInteger fakeChallenge = randomExponent();
        BigInteger fakeResponse = randomExponent();
        BigInteger fakeElement;
        if (chosen) {
            fakeElement = c2;
        } else {
            fakeElement = c2.multiply(G_INVERSE).mod(P);
        }
        BigInteger fakeA = BallotVerifier.commitment(G, fakeResponse, c1, fakeChallenge);
        BigInteger fakeB = BallotVerifier.commitment(h, fakeResponse, fakeElement, fakeChallenge);

        if (chosen) {
            BigInteger challenge = ProofChallenges.binary(electionId, tokenValue, optionId,
                    h, c1, c2, fakeA, fakeB, realA, realB);
            BigInteger realChallenge = challenge.subtract(fakeChallenge).mod(Q);
            return new BinaryProof(fakeChallenge, realChallenge, fakeResponse, response(u, realChallenge, r));
        }
        BigInteger challenge = ProofChallenges.binary(electionId, tokenValue, optionId,
                h, c1, c2, realA, realB, fakeA, fakeB);
        BigInteger realChallenge = challenge.subtract(fakeChallenge).mod(Q);
        return new BinaryProof(realChallenge, fakeChallenge, response(u, realChallenge, r), fakeResponse);
    }

    private SumProof proveSum(BigInteger randomnessSum, BigInteger product1, BigInteger product2,
                              byte[] tokenValue) {
        BigInteger u = randomExponent();
        BigInteger challenge = ProofChallenges.sum(electionId, tokenValue,
                h, product1, product2, G.modPow(u, P), h.modPow(u, P));
        return new SumProof(challenge, response(u, challenge, randomnessSum));
    }

    /** u - challenge * secret mod q */
    private static BigInteger response(BigInteger u, BigInteger challenge, BigInteger secret) {
        return u.subtract(challenge.multiply(secret)).mod(Q);
    }

    /** Uniform value in [1, q). */
    private BigInteger randomExponent() {
        BigInteger value;
        do {
            value = new BigInteger(Q.bitLength(), random);
        } while (value.signum() == 0 || value.compareTo(Q) >= 0);
        return value;
    }
}
