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
import java.util.ArrayList;
import java.util.List;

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

    /** Certificates created with keytool, which is part of the JDK. */
    private void keytool(String... options) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-keystore", folder.resolve("test.p12").toString(), "-storepass", "test-only"));
        command.addAll(List.of(options));
        if (new ProcessBuilder(command).inheritIO().start().waitFor() != 0) {
            throw new IOException("keytool failed");
        }
    }

    private void newCertificate(String alias, String name, String file, String... options) throws Exception {
        List<String> command = new ArrayList<>(List.of("-genkeypair", "-alias", alias, "-dname", "CN=" + name,
                "-keyalg", "EC", "-groupname", "secp256r1"));
        command.addAll(List.of(options));
        keytool(command.toArray(String[]::new));
        keytool("-exportcert", "-rfc", "-alias", alias, "-file", folder.resolve(file).toString());
    }

    @Test
    void signingCertificatesAreChecked() throws Exception {
        newCertificate("ca", "OpenUrna Local CA", "ca.crt", "-ext", "bc:c");
        newCertificate("box-1", "ballot-box-1", "ballot-box-1.sign.crt", "-signer", "ca");
        newCertificate("box-2", "ballot-box-1", "ballot-box-2.sign.crt", "-signer", "ca");
        newCertificate("box-3", "ballot-box-3", "ballot-box-3.sign.crt");
        Files.copy(folder.resolve("ballot-box-1.sign.crt"), folder.resolve("sign.crt"));
        ComponentCertificates certificates = new ComponentCertificates(folder);

        assertEquals("ballot-box-1", certificates.signerName());
        assertEquals("EC", certificates.signingCertificate("ballot-box-1").getPublicKey().getAlgorithm());
        assertThrows(IllegalStateException.class, () -> certificates.signingCertificate("ballot-box-2"));
        assertThrows(IllegalStateException.class, () -> certificates.signingCertificate("ballot-box-3"));
    }
}
