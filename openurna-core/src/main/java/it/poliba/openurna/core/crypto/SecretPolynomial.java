package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/**
 * Secret polynomial chosen by one scrutineer node in the distributed key generation (Pedersen).
 * The election secret is the sum of the constant terms of all the nodes: nobody ever knows it.
 */
public final class SecretPolynomial {

    /** Constant term first. */
    private final List<BigInteger> coefficients;

    private SecretPolynomial(List<BigInteger> coefficients) {
        this.coefficients = coefficients;
    }

    /** @param threshold number of coefficients: the nodes needed to decrypt */
    public static SecretPolynomial random(int threshold) {
        if (threshold < 1) {
            throw new IllegalArgumentException("The threshold must be at least 1");
        }
        return new SecretPolynomial(Stream.generate(RandomExponent::next).limit(threshold).toList());
    }

    /** Public commitments g^a to the coefficients (Feldman): they do not reveal the secret. */
    public List<BigInteger> commitments() {
        return coefficients.stream().map(coefficient -> G.modPow(coefficient, P)).toList();
    }

    /** Value of the polynomial for one node: it must be sent only to that node. */
    public BigInteger shareFor(int scrutineerIndex) {
        if (scrutineerIndex < 1) {
            throw new IllegalArgumentException("The value in 0 is the secret: the nodes start from 1");
        }
        BigInteger x = BigInteger.valueOf(scrutineerIndex);
        BigInteger value = BigInteger.ZERO;
        for (BigInteger coefficient : coefficients.reversed()) {
            value = value.multiply(x).add(coefficient).mod(Q);
        }
        return value;
    }

    /**
     * Proves that this node knows its secret, without revealing it. The proof is valid only for
     * this node and this attempt, so nobody can copy it.
     */
    public SecretProof prove(String electionId, String attemptId, int scrutineerIndex) {
        BigInteger u = RandomExponent.next();
        List<BigInteger> elements = new ArrayList<>(commitments());
        elements.add(G.modPow(u, P));
        BigInteger challenge = ProofChallenges.keyGeneration(electionId, attemptId, scrutineerIndex, elements);
        BigInteger response = u.subtract(challenge.multiply(coefficients.getFirst())).mod(Q);
        return new SecretProof(challenge, response);
    }

    @Override
    public String toString() {
        return "SecretPolynomial[...]";
    }
}