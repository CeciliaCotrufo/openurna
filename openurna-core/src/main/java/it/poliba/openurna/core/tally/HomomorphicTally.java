package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.bulletin.payload.DecryptionShare;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/**
 * Counts the encrypted ballots without decrypting any of them (RF11, RNF1): the product
 * of the ciphertexts of an option encrypts its total, and only that total is decrypted
 * with the partial decryptions of the scrutineers. Used by the tally and by the public
 * recount, so both run the same code (RNF4).
 * <p>
 * The proofs of the partial decryptions must be checked by the caller.
 */
public final class HomomorphicTally {

    private HomomorphicTally() {
    }

    /**
     * @param ballots  all the ballots of the election, already checked
     * @param partials one for each scrutineer, at least as many as the threshold
     * @throws IllegalArgumentException if the totals cannot be decrypted, because the partial
     *                                  decryptions are wrong or not enough
     */
    public static ElectionResult count(ElectionConfig config, List<EncryptedBallot> ballots,
                                       List<PartialDecryptionPayload> partials) {
        Map<Integer, BigInteger> coefficients = lagrangeCoefficients(
                partials.stream().map(PartialDecryptionPayload::scrutineerIndex).toList());
        Map<String, ElGamalCiphertext> encrypted = encryptedTotals(config, ballots);

        List<BallotOption> votes = new ArrayList<>();
        for (BallotOption option : config.options()) {
            BigInteger mask = BigInteger.ONE;
            for (PartialDecryptionPayload partial : partials) {
                BigInteger share = partialValue(partial, option.id());
                mask = mask.multiply(share.modPow(coefficients.get(partial.scrutineerIndex()), P)).mod(P);
            }
            BigInteger power = encrypted.get(option.id()).c2().multiply(mask.modInverse(P)).mod(P);
            votes.addAll(Collections.nCopies(exponentOf(power, ballots.size(), option), option));
        }
        if (votes.size() != ballots.size()) {
            throw new IllegalArgumentException("The totals do not match the number of ballots");
        }
        return new CountingRuleRegistry().get(config.countingRule()).tally(votes, config);
    }

    /**
     * Product of the ciphertexts of each option: the base of the partial decryptions. Every
     * option has a total, equal to (1, 1) if nobody voted.
     */
    public static Map<String, ElGamalCiphertext> encryptedTotals(ElectionConfig config, List<EncryptedBallot> ballots) {
        Map<String, ElGamalCiphertext> totals = new HashMap<>();
        config.options().forEach(option ->
                totals.put(option.id(), new ElGamalCiphertext(BigInteger.ONE, BigInteger.ONE)));
        for (EncryptedBallot ballot : ballots) {
            for (EncryptedSelection selection : ballot.selections()) {
                totals.merge(selection.optionId(), selection.ciphertext(), (a, b) -> new ElGamalCiphertext(
                        a.c1().multiply(b.c1()).mod(P), a.c2().multiply(b.c2()).mod(P)));
            }
        }
        return totals;
    }

    /** Coefficients that rebuild, in the exponent, the secret key shared among the scrutineers. */
    private static Map<Integer, BigInteger> lagrangeCoefficients(List<Integer> indexes) {
        Map<Integer, BigInteger> coefficients = new HashMap<>();
        for (int i : indexes) {
            BigInteger coefficient = BigInteger.ONE;
            for (int j : indexes) {
                if (i != j) {
                    coefficient = coefficient.multiply(BigInteger.valueOf(j))
                            .multiply(BigInteger.valueOf(j - i).modInverse(Q)).mod(Q);
                }
            }
            if (coefficients.put(i, coefficient) != null) {
                throw new IllegalArgumentException("Scrutineer " + i + " appears twice");
            }
        }
        return coefficients;
    }

    private static BigInteger partialValue(PartialDecryptionPayload partial, String optionId) {
        return partial.shares().stream()
                .filter(share -> optionId.equals(share.optionId()))
                .map(DecryptionShare::partialValue)
                .filter(GroupParameters::isInSubgroup)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Scrutineer " + partial.scrutineerIndex() + " has no valid share for " + optionId));
    }

    /** Finds m from g^m: the total cannot be more than the number of ballots. */
    private static int exponentOf(BigInteger power, int max, BallotOption option) {
        BigInteger candidate = BigInteger.ONE;
        for (int m = 0; m <= max; m++) {
            if (candidate.equals(power)) {
                return m;
            }
            candidate = candidate.multiply(G).mod(P);
        }
        throw new IllegalArgumentException("The total of " + option.id() + " cannot be decrypted");
    }
}
