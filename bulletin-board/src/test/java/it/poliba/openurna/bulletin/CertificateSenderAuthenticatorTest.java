package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.PayloadEntry;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.crypto.EcdsaSigner;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CertificateSenderAuthenticatorTest {

    private static final byte[] JSON = "{}".getBytes(StandardCharsets.UTF_8);

    private final Map<String, KeyPair> keys = Map.of("commission-panel", newKeys(), "ballot-box-1", newKeys(),
            "scrutineer-1", newKeys(), "scrutineer-2", newKeys());
    private final SenderAuthenticator authenticator =
            new CertificateSenderAuthenticator(name -> keys.get(name).getPublic());

    private static KeyPair newKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private String sign(String component, EntryType type, byte[] json) {
        return Base64.getEncoder().encodeToString(new EcdsaSigner(keys.get(component).getPrivate())
                .sign(PayloadEntry.senderBytes(type, json)));
    }

    private void assertForbidden(String caller, EntryType type, byte[] json, String signature) {
        assertThrows(ForbiddenSenderException.class,
                () -> authenticator.authenticate(caller, type, json, signature));
    }

    @Test
    void theOwnerOfTheTypeCanWrite() {
        String signature = sign("ballot-box-1", EntryType.VOTE, JSON);
        AuthenticatedSender sender = authenticator.authenticate("ballot-box-1", EntryType.VOTE, JSON, signature);
        assertEquals("ballot-box-1", sender.name());
        assertEquals(signature, sender.signature());
    }

    @Test
    void theOthersCannot() {
        assertForbidden(null, EntryType.VOTE, JSON, sign("ballot-box-1", EntryType.VOTE, JSON));
        assertForbidden("commission-panel", EntryType.VOTE, JSON, sign("commission-panel", EntryType.VOTE, JSON));
        assertForbidden("ballot-box-1", EntryType.RESULT, JSON, sign("ballot-box-1", EntryType.RESULT, JSON));
    }

    @Test
    void theContentMustBeSignedByTheSender() {
        assertForbidden("ballot-box-1", EntryType.VOTE, JSON, null);
        assertForbidden("ballot-box-1", EntryType.VOTE, JSON, "not Base64!");
        assertForbidden("ballot-box-1", EntryType.VOTE, JSON, sign("commission-panel", EntryType.VOTE, JSON));
        assertForbidden("ballot-box-1", EntryType.VOTE, JSON, sign("ballot-box-1", EntryType.SEAL, JSON));
    }

    @Test
    void aScrutineerWritesOnlyItsOwnDecryption() {
        byte[] json = BulletinJson.write(new PartialDecryptionPayload("demo", 1, "hash", List.of()));
        EntryType type = EntryType.PARTIAL_DECRYPTION;
        authenticator.authenticate("scrutineer-1", type, json, sign("scrutineer-1", type, json));
        assertForbidden("scrutineer-2", type, json, sign("scrutineer-2", type, json));
    }
}
