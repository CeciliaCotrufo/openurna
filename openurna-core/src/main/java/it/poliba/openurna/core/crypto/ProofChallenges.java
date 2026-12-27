package it.poliba.openurna.core.crypto;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.util.List;

/**
 * Challenges of the ballot proofs (Fiat-Shamir). Each hash covers the election, the token and,
 * for the 0/1 proofs, the option: a proof copied into another ballot is no longer valid.
 * The JavaScript client uses exactly the same format.
 */
final class ProofChallenges {

    private static final String BINARY_LABEL = "openurna-binary-proof";
    private static final String SUM_LABEL = "openurna-sum-proof";
    private static final String PARTIAL_DECRYPTION_LABEL = "openurna-partial-decryption";
    private static final String KEY_GENERATION_LABEL = "openurna-key-generation";

    private ProofChallenges() {
    }

    /** Elements must be h, c1, c2, a0, b0, a1, b1. */
    static BigInteger binary(String electionId, byte[] tokenValue, String optionId, BigInteger... elements) {
        return hash(BINARY_LABEL, electionId, tokenValue, optionId, elements);
    }

    /** Elements must be h, product of all c1, product of all c2, a, b. */
    static BigInteger sum(String electionId, byte[] tokenValue, BigInteger... elements) {
        return hash(SUM_LABEL, electionId, tokenValue, null, elements);
    }

    /** Elements must be the verification key of the node, C1, the partial value, a, b. */
    static BigInteger partialDecryption(String electionId, int scrutineerIndex, String sealHash, String optionId,
                                        BigInteger... elements) {

        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream();
             DataOutputStream out = new DataOutputStream(buffer)) {
            CanonicalEncoding.writeString(out, PARTIAL_DECRYPTION_LABEL);
            CanonicalEncoding.writeString(out, electionId);
            out.writeInt(scrutineerIndex);
            CanonicalEncoding.writeString(out, sealHash);
            CanonicalEncoding.writeString(out, optionId);
            for (BigInteger element : elements) {
                CanonicalEncoding.writeFixed(out, element, GroupParameters.ELEMENT_BYTES);
            }
            out.flush();
            return new BigInteger(Hashes.sha256Hex(buffer.toByteArray()), 16).mod(GroupParameters.Q);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Elements must be all the commitments of the node, then g^u. */
    static BigInteger keyGeneration(String electionId, String attemptId, int scrutineerIndex,
                                    List<BigInteger> elements) {
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream();
             DataOutputStream out = new DataOutputStream(buffer)) {
            CanonicalEncoding.writeString(out, KEY_GENERATION_LABEL);
            CanonicalEncoding.writeString(out, electionId);
            CanonicalEncoding.writeString(out, attemptId);
            out.writeInt(scrutineerIndex);
            for (BigInteger element : elements) {
                CanonicalEncoding.writeFixed(out, element, GroupParameters.ELEMENT_BYTES);
            }
            out.flush();
            return new BigInteger(Hashes.sha256Hex(buffer.toByteArray()), 16).mod(GroupParameters.Q);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BigInteger hash(String label, String electionId, byte[] tokenValue, String optionId,
                                   BigInteger... elements) {
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream();
             DataOutputStream out = new DataOutputStream(buffer)) {
            CanonicalEncoding.writeString(out, label);
            CanonicalEncoding.writeString(out, electionId);
            CanonicalEncoding.writeBytes(out, tokenValue);
            if (optionId != null) {
                CanonicalEncoding.writeString(out, optionId);
            }
            for (BigInteger element : elements) {
                CanonicalEncoding.writeFixed(out, element, GroupParameters.ELEMENT_BYTES);
            }
            out.flush();
            return new BigInteger(Hashes.sha256Hex(buffer.toByteArray()), 16).mod(GroupParameters.Q);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
