package it.poliba.openurna.core.crypto;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/**
 * Checks and results of the distributed key generation (Pedersen, with Feldman commitments).
 * Each node sends a share of its polynomial to every node: the receiver checks it against
 * the public commitments, so a node that cheats is found before the election starts.
 */
public final class KeyGeneration {

    private KeyGeneration() {
    }

    /** Commitments of one node: one element of the group for each coefficient. */
    public static boolean areValidCommitments(List<BigInteger> commitments, int threshold) {
        return commitments.size() == threshold && commitments.stream().allMatch(GroupParameters::isInSubgroup);
    }

    /** Checks that a node knows the secret behind its first commitment (Schnorr). */
    public static boolean isValidProof(SecretProof proof, String electionId, String attemptId, int scrutineerIndex,
                                       List<BigInteger> commitments) {
        List<BigInteger> elements = new ArrayList<>(commitments);
        elements.add(BallotVerifier.commitment(G, proof.response(), commitments.getFirst(), proof.challenge()));
        return proof.challenge().equals(
                ProofChallenges.keyGeneration(electionId, attemptId, scrutineerIndex, elements));
    }

    /**
     * Checks a received share: g^share must be the value of the committed polynomial.
     *
     * @param scrutineerIndex node that received the share
     * @param commitments     valid commitments of the node that sent it
     */
    public static boolean isValidShare(BigInteger share, int scrutineerIndex, List<BigInteger> commitments) {
        return GroupParameters.isExponent(share)
                && G.modPow(share, P).equals(valueInTheExponent(commitments, scrutineerIndex));
    }

    /** Secret share of the election key held by a node: the sum of the shares it received. */
    public static BigInteger secretShare(Collection<BigInteger> receivedShares) {
        return receivedShares.stream().reduce(BigInteger.ZERO, BigInteger::add).mod(Q);
    }

    /** Public key of the election: the product of the first commitment of every node. */
    public static BigInteger electionKey(Collection<List<BigInteger>> allCommitments) {
        return allCommitments.stream().map(List::getFirst)
                .reduce(BigInteger.ONE, (product, commitment) -> product.multiply(commitment).mod(P));
    }

    /** Public key g^x of the share of a node, computed by anybody from the commitments. */
    public static BigInteger verificationKey(int scrutineerIndex, Collection<List<BigInteger>> allCommitments) {
        return allCommitments.stream().map(commitments -> valueInTheExponent(commitments, scrutineerIndex))
                .reduce(BigInteger.ONE, (product, value) -> product.multiply(value).mod(P));
    }

    /** g^f(x) from the commitments to the coefficients of f. */
    private static BigInteger valueInTheExponent(List<BigInteger> commitments, int x) {
        BigInteger result = BigInteger.ONE;
        for (BigInteger commitment : commitments.reversed()) {
            result = result.modPow(BigInteger.valueOf(x), P).multiply(commitment).mod(P);
        }
        return result;
    }
}