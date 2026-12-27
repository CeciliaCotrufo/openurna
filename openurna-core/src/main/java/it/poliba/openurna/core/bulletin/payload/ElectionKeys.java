package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.crypto.GroupParameters;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static it.poliba.openurna.core.crypto.GroupParameters.P;

/**
 * Public result of the distributed key generation: nobody knows the private key.
 *
 * @param threshold   scrutineers needed to decrypt the totals
 * @param scrutineers one for each node, in order of index
 */
public record ElectionKeys(BigInteger electionKey, int threshold, List<ScrutineerKey> scrutineers) {

    public ElectionKeys {
        Objects.requireNonNull(electionKey, "electionKey");
        scrutineers = List.copyOf(scrutineers);
        if (threshold < 1 || threshold > scrutineers.size()) {
            throw new IllegalArgumentException("Invalid threshold: " + threshold);
        }
    }

    /**
     * Checks that the keys really come from the commitments (Feldman): the election key is the
     * product of the constant terms, and each verification key is the value of all the
     * polynomials at the index of the node. With wrong keys the votes could not be decrypted.
     */
    public boolean areConsistent() {
        for (int i = 0; i < scrutineers.size(); i++) {
            if (scrutineers.get(i).index() != i + 1 || scrutineers.get(i).commitments().size() != threshold) {
                return false;
            }
        }
        boolean allInTheGroup = scrutineers.stream()
                .flatMap(node -> Stream.concat(Stream.of(node.verificationKey()), node.commitments().stream()))
                .allMatch(GroupParameters::isInSubgroup);
        return allInTheGroup
                && electionKey.equals(valueAt(0))
                && scrutineers.stream().allMatch(node -> node.verificationKey().equals(valueAt(node.index())));
    }

    /** g^F(x), where F is the sum of the secret polynomials: product of C_jk^(x^k). */
    private BigInteger valueAt(int x) {
        BigInteger result = BigInteger.ONE;
        for (ScrutineerKey node : scrutineers) {
            for (int k = 0; k < threshold; k++) {
                BigInteger exponent = BigInteger.valueOf(x).pow(k);
                result = result.multiply(node.commitments().get(k).modPow(exponent, P)).mod(P);
            }
        }
        return result;
    }
}
