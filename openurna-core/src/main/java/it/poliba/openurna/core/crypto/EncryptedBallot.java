package it.poliba.openurna.core.crypto;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Encrypted ballot: one exponential ElGamal ciphertext per option, a proof that each
 * encrypts 0 or 1 and a proof that they sum to 1. Only per-option totals are ever
 * decrypted (homomorphic tally), never a single ballot (RNF1).
 * Selections must follow the option order of the election configuration: the order
 * is part of the canonical encoding.
 */
public record EncryptedBallot(String electionId, List<EncryptedSelection> selections, SumProof sumProof) {

    /** Option id of the blank ballot, needed because exactly one option must be chosen. */
    public static final String BLANK_OPTION = "BLANK";

    public EncryptedBallot {
        Objects.requireNonNull(electionId, "electionId");
        Objects.requireNonNull(selections, "selections");
        Objects.requireNonNull(sumProof, "sumProof");
        if(electionId.isBlank()) {
            throw new IllegalArgumentException("electionId must not be blank");
        }
        if(selections.isEmpty()) {
            throw new IllegalArgumentException("A ballot needs at least one selection");
        }
        selections = List.copyOf(selections);
        var seen = new HashSet<String>();
        for(EncryptedSelection selection : selections) {
            if(!seen.add(selection.optionId())) {
                throw new IllegalArgumentException("Duplicate option " + selection.optionId());
            }
        }
    }

    /**
     * electionId, number of selections, then for each selection its optionId,
     * ciphertext and proof, and finally the sum proof.
     */
    public byte[] canonicalBytes() {
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream();
             DataOutputStream out = new DataOutputStream(buffer)) {
            CanonicalEncoding.writeString(out, electionId);
            out.writeInt(selections.size());
            for(EncryptedSelection selection : selections) {
                CanonicalEncoding.writeString(out, selection.optionId());
                out.write(selection.ciphertext().canonicalBytes());
                out.write(selection.proof().canonicalBytes());
            }
            out.write(sumProof.canonicalBytes());
            out.flush();
            return buffer.toByteArray();
        } catch(IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Hash of the ballot, signed by the ballot box and given to the voter as receipt. */
    public String receiptHash() {
        return Hashes.sha256Hex(canonicalBytes());
    }
}
