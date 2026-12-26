package it.poliba.openurna.identity.token;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BlindSignerTest {

    private static KeyPair keyPair;
    private static BlindSigner signer;

    @BeforeAll
    static void createKey() {
        keyPair = BlindSigner.generateKeyPair();
        signer = new BlindSigner(keyPair.getPrivate().getEncoded());
    }

    private static BlindingClient newClient() throws Exception {
        return new BlindingClient(keyPair.getPublic().getEncoded());
    }

    @Test
    void unblindedSignatureIsValid() throws Exception {
        BlindingClient client = newClient();
        byte[] signature = client.unblind(signer.sign(client.blindedMessage()));
        assertTrue(client.isValid(signature));
    }

    @Test
    void signatureOfAnotherTokenIsNotValid() throws Exception {
        BlindingClient client = newClient();
        BlindingClient other = newClient();
        byte[] signature = client.unblind(signer.sign(client.blindedMessage()));
        assertFalse(other.isValid(signature));
    }

    @Test
    void signatureIsNotValidForAnotherElection() throws Exception {
        KeyPair otherElection = BlindSigner.generateKeyPair();
        BlindingClient client = newClient();
        byte[] signature = client.unblind(signer.sign(client.blindedMessage()));
        assertTrue(client.isValid(signature));
        assertFalse(client.isValidFor(signature, otherElection.getPublic().getEncoded()));
    }

    @Test
    void sameMessageGivesSameSignature() throws Exception {
        byte[] blinded = newClient().blindedMessage();
        assertArrayEquals(signer.sign(blinded), signer.sign(blinded));
    }

    @Test
    void malformedMessagesAreRejected() {
        byte[] outOfRange = new byte[BlindSigner.MESSAGE_BYTES];
        Arrays.fill(outOfRange, (byte) 0xFF);
        assertThrows(IllegalArgumentException.class, () -> signer.sign(null));
        assertThrows(IllegalArgumentException.class, () -> signer.sign(new byte[10]));
        assertThrows(IllegalArgumentException.class, () -> signer.sign(outOfRange));
    }
}
