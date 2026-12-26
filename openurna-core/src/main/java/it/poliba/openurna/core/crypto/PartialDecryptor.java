package it.poliba.openurna.core.crypto;

import it.poliba.openurna.core.bulletin.payload.DecryptionShare;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/**
 * Partial decryption done by one scrutineer node (RF11). It works only on the encrypted totals,
 * never on a single ballot, and proves that the node used its own share without revealing it.
 */
public final class PartialDecryptor {

    private PartialDecryptor() {
    }

    /**
     * @param secretShare share x of the election key, known only by this node
     * @param totals      encrypted total of every option
     */
    public static PartialDecryptionPayload decrypt(String electionId, int scrutineerIndex, String sealHash,
                                                   BigInteger secretShare, Map<String, ElGamalCiphertext> totals) {
        List<DecryptionShare> shares = totals.entrySet().stream()
                .map(total -> decryptTotal(electionId, scrutineerIndex, sealHash, secretShare,
                        total.getKey(), total.getValue().c1()))
                .toList();
        return new PartialDecryptionPayload(electionId, scrutineerIndex, sealHash, shares);
    }

    /** Chaum-Pedersen proof that g^x and c1^x have the same exponent x. */
    private static DecryptionShare decryptTotal(String electionId, int scrutineerIndex, String sealHash,
                                                BigInteger secretShare, String optionId, BigInteger c1) {
        BigInteger verificationKey = G.modPow(secretShare, P);
        BigInteger partialValue = c1.modPow(secretShare, P);

        BigInteger u = RandomExponent.next();
        BigInteger challenge = ProofChallenges.partialDecryption(electionId, scrutineerIndex, sealHash, optionId,
                verificationKey, c1, partialValue, G.modPow(u, P), c1.modPow(u, P));
        BigInteger response = u.subtract(challenge.multiply(secretShare)).mod(Q);
        return new DecryptionShare(optionId, partialValue, challenge, response);
    }
}