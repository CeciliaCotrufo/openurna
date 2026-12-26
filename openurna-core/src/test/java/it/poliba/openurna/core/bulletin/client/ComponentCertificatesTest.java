package it.poliba.openurna.core.bulletin.client;

import org.bouncycastle.asn1.sec.SECObjectIdentifiers;
import org.bouncycastle.util.io.pem.PemObject;
import org.bouncycastle.util.io.pem.PemWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ComponentCertificatesTest {

    @TempDir
    Path folder;

    private static ECPrivateKey newKey() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(256);
        return (ECPrivateKey) generator.generateKeyPair().getPrivate();
    }

    private void writeSigningKey(String type, byte[] content) throws IOException {
        try (PemWriter writer = new PemWriter(Files.newBufferedWriter(folder.resolve("sign.key")))) {
            writer.writeObject(new PemObject(type, content));
        }
    }

    /** The format of {@code openssl ecparam -genkey}, used by generate-certs.sh. */
    @Test
    void readsTheKeysOfOpenSsl() throws Exception {
        ECPrivateKey key = newKey();
        writeSigningKey("EC PRIVATE KEY",
                new org.bouncycastle.asn1.sec.ECPrivateKey(256, key.getS(), SECObjectIdentifiers.secp256r1).getEncoded());

        assertEquals(key.getS(), ((ECPrivateKey) new ComponentCertificates(folder).signingKey()).getS());
    }

    @Test
    void readsPkcs8Keys() throws Exception {
        ECPrivateKey key = newKey();
        writeSigningKey("PRIVATE KEY", key.getEncoded());

        assertEquals(key.getS(), ((ECPrivateKey) new ComponentCertificates(folder).signingKey()).getS());
    }

    @Test
    void missingKeyStopsTheStart() {
        ComponentCertificates certificates = new ComponentCertificates(folder);

        assertThrows(UncheckedIOException.class, certificates::signingKey);
    }
}
