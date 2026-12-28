package it.poliba.openurna.core.crypto;

import org.bouncycastle.crypto.CipherParameters;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.engines.RSAEngine;
import org.bouncycastle.crypto.signers.PSSSigner;
import org.bouncycastle.crypto.util.PublicKeyFactory;

import java.io.IOException;

/**
 * Checks that a voting token was signed by the identity server (RFC 9474,
 * RSABSSA-SHA384-PSS-Deterministic). Every election has its own key, so a token of
 * another election is refused. Used by the ballot box and by the verifier.
 */
public final class TokenSignature {

    private static final int SALT_BYTES = 48;

    private TokenSignature() {
    }

    /**
     * @param tokenKey public key of the election (X.509 encoding)
     * @throws IllegalArgumentException if the key is not valid
     */
    public static boolean isValid(VotingToken token, byte[] tokenKey) {
        return isValid(token, publicKey(tokenKey));
    }

    static boolean isValid(VotingToken token, CipherParameters tokenKey) {
        PSSSigner verifier = new PSSSigner(new RSAEngine(), new SHA384Digest(), SALT_BYTES);
        verifier.init(false, tokenKey);
        verifier.update(token.value(), 0, VotingToken.VALUE_BYTES);
        return verifier.verifySignature(token.signature());
    }

    static CipherParameters publicKey(byte[] encoded) {
        try {
            return PublicKeyFactory.createKey(encoded);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid token key", e);
        }
    }
}
