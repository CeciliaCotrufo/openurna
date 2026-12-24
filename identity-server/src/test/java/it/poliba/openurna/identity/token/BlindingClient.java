package it.poliba.openurna.identity.token;

import java.io.IOException;
import java.security.SecureRandom;
import org.bouncycastle.crypto.CryptoException;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.engines.RSABlindingEngine;
import org.bouncycastle.crypto.engines.RSAEngine;
import org.bouncycastle.crypto.generators.RSABlindingFactorGenerator;
import org.bouncycastle.crypto.params.RSABlindingParameters;
import org.bouncycastle.crypto.params.RSAKeyParameters;
import org.bouncycastle.crypto.signers.PSSSigner;
import org.bouncycastle.crypto.util.PublicKeyFactory;

/**
 * Plays the role of the browser in the tests: chooses the token value, blinds
 * it, unblinds the signature and verifies it.
 */
final class BlindingClient {

    private static final int SALT_BYTES = 48;

    private final byte[] tokenValue = new byte[32];
    private final RSAKeyParameters publicKey;
    private final RSABlindingParameters blinding;

    BlindingClient(byte[] encodedPublicKey) throws IOException {
        new SecureRandom().nextBytes(tokenValue);
        publicKey = (RSAKeyParameters) PublicKeyFactory.createKey(encodedPublicKey);
        RSABlindingFactorGenerator generator = new RSABlindingFactorGenerator();
        generator.init(publicKey);
        blinding = new RSABlindingParameters(publicKey, generator.generateBlindingFactor());
    }

    byte[] blindedMessage() throws CryptoException {
        PSSSigner signer = new PSSSigner(new RSABlindingEngine(), new SHA384Digest(), SALT_BYTES);
        signer.init(true, blinding);
        signer.update(tokenValue, 0, tokenValue.length);
        return signer.generateSignature();
    }

    byte[] unblind(byte[] blindSignature) {
        RSABlindingEngine engine = new RSABlindingEngine();
        engine.init(false, blinding);
        return engine.processBlock(blindSignature, 0, blindSignature.length);
    }

    boolean isValid(byte[] signature) {
        return isValid(signature, publicKey);
    }

    boolean isValidFor(byte[] signature, byte[] otherPublicKey) throws IOException {
        return isValid(signature, (RSAKeyParameters) PublicKeyFactory.createKey(otherPublicKey));
    }

    private boolean isValid(byte[] signature, RSAKeyParameters key) {
        PSSSigner verifier = new PSSSigner(new RSAEngine(), new SHA384Digest(), SALT_BYTES);
        verifier.init(false, key);
        verifier.update(tokenValue, 0, tokenValue.length);
        return verifier.verifySignature(signature);
    }
}
