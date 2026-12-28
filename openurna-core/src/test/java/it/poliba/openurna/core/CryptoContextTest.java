package it.poliba.openurna.core;

import it.poliba.openurna.core.crypto.ElectionPublicKeys;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.crypto.VotingToken;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CryptoContextTest {

    private static final BigInteger ELECTION_KEY = GroupParameters.G;

    private final CryptoContext context = CryptoContext.getInstance();

    private static KeyPair newTokenKeys() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(3072);
        return generator.generateKeyPair();
    }

    private static VotingToken tokenSignedWith(KeyPair keys) throws GeneralSecurityException {
        byte[] value = new byte[VotingToken.VALUE_BYTES];
        Signature signer = Signature.getInstance("RSASSA-PSS");
        signer.setParameter(new PSSParameterSpec("SHA-384", "MGF1", MGF1ParameterSpec.SHA384, 48, 1));
        signer.initSign(keys.getPrivate());
        signer.update(value);
        return new VotingToken(value, signer.sign());
    }

    @Test
    void thereIsOnlyOneInstanceEvenWithManyThreads() {
        Set<CryptoContext> instances = IntStream.range(0, 1000).parallel()
                .mapToObj(i -> CryptoContext.getInstance()).collect(Collectors.toSet());
        assertEquals(Set.of(context), instances);
    }

    @Test
    void theKeysOfAnElectionAreReadOnce() throws GeneralSecurityException {
        byte[] tokenKey = newTokenKeys().getPublic().getEncoded();
        ElectionPublicKeys keys = context.keysOf(tokenKey, ELECTION_KEY);
        assertEquals(ELECTION_KEY, keys.electionPublicKey());
        assertSame(keys, context.keysOf(tokenKey.clone(), ELECTION_KEY));
        assertNotSame(keys, context.keysOf(tokenKey, BigInteger.ONE));

        // Changing the array does not change the keys already read
        byte[] original = tokenKey.clone();
        tokenKey[tokenKey.length - 1] ^= 1;
        assertSame(keys, context.keysOf(original, ELECTION_KEY));
    }

    @Test
    void aTokenIsValidOnlyForItsElection() throws GeneralSecurityException {
        KeyPair first = newTokenKeys();
        KeyPair second = newTokenKeys();
        VotingToken token = tokenSignedWith(first);
        assertTrue(context.keysOf(first.getPublic().getEncoded(), ELECTION_KEY).hasSigned(token));
        assertFalse(context.keysOf(second.getPublic().getEncoded(), ELECTION_KEY).hasSigned(token));
    }

    @Test
    void aWrongKeyIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> context.keysOf(new byte[] {1, 2, 3}, ELECTION_KEY));
    }
}
