package it.poliba.openurna.core.crypto;

import org.bouncycastle.crypto.CipherParameters;

import java.math.BigInteger;

/**
 * Public keys of one election, ready to be used. Immutable: many threads can share them.
 *
 * @param tokenVerificationKey checks the voting tokens
 * @param electionPublicKey    encrypts the ballots
 */
public record ElectionPublicKeys(CipherParameters tokenVerificationKey, BigInteger electionPublicKey) {

    /** @throws IllegalArgumentException if the token key is not valid */
    public static ElectionPublicKeys of(byte[] tokenKey, BigInteger electionKey) {
        return new ElectionPublicKeys(TokenSignature.publicKey(tokenKey), electionKey);
    }

    /** True if the identity server signed this token for this election. */
    public boolean hasSigned(VotingToken token) {
        return TokenSignature.isValid(token, tokenVerificationKey);
    }
}
