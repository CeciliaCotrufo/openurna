package it.poliba.openurna.core.crypto;

import java.util.Objects;

/** Encryption of one option of the ballot (1 if chosen, 0 otherwise) with its 0/1 proof. */
public record EncryptedSelection(String optionId, ElGamalCiphertext ciphertext, BinaryProof proof) {
    public EncryptedSelection{
        Objects.requireNonNull(optionId, "optionId");
        Objects.requireNonNull(ciphertext, "ciphertext");
        Objects.requireNonNull(proof, "proof");
        if(optionId.isBlank()){
            throw new IllegalArgumentException("optionId must not be blank");
        }
    }
}
