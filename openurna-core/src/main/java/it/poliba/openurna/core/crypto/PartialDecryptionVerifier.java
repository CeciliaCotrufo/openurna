package it.poliba.openurna.core.crypto;

import it.poliba.openurna.core.bulletin.payload.DecryptionShare;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;

import java.math.BigInteger;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static it.poliba.openurna.core.crypto.GroupParameters.G;

/**
 * Checks a partial decryption with public data only: a scrutineer that publishes wrong values
 * is found, and cannot change the totals. Used by the commission panel and by the verifier.
 */
public final class PartialDecryptionVerifier {

    private PartialDecryptionVerifier() {
    }

    /**
     * @param verificationKey public key g^x of the node, published in CONFIG
     * @param totals          encrypted total of every option of the election
     * @return false if an option is missing or repeated, or if any proof is wrong
     */
    public static boolean isValid(PartialDecryptionPayload partial, BigInteger verificationKey,
                                  Map<String, ElGamalCiphertext> totals) {
        Set<String> optionIds = partial.shares().stream().map(DecryptionShare::optionId).collect(Collectors.toSet());
        if (partial.shares().size() != totals.size() || !optionIds.equals(totals.keySet())) {
            return false;
        }
        return GroupParameters.isInSubgroup(verificationKey)
                && partial.shares().stream().allMatch(
                share -> isValid(partial, share, verificationKey, totals.get(share.optionId()).c1()));
    }

    private static boolean isValid(PartialDecryptionPayload partial, DecryptionShare share,
                                   BigInteger verificationKey, BigInteger c1) {
        BigInteger challenge = share.proofChallenge();
        BigInteger response = share.proofResponse();
        if (!GroupParameters.isInSubgroup(share.partialValue())
                || !GroupParameters.isExponent(challenge) || !GroupParameters.isExponent(response)) {
            return false;
        }
        BigInteger a = BallotVerifier.commitment(G, response, verificationKey, challenge);
        BigInteger b = BallotVerifier.commitment(c1, response, share.partialValue(), challenge);
        return challenge.equals(ProofChallenges.partialDecryption(partial.electionId(), partial.scrutineerIndex(),
                partial.sealHash(), share.optionId(), verificationKey, c1, share.partialValue(), a, b));
    }
}