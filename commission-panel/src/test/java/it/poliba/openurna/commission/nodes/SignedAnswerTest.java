package it.poliba.openurna.commission.nodes;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The certificates are created with keytool, which is part of the JDK. */
class SignedAnswerTest {

    private static final byte[] PAYLOAD = "{\"electionId\":\"demo-2026\"}".getBytes(StandardCharsets.UTF_8);
    private static final char[] PASSWORD = "test-only".toCharArray();

    @TempDir
    static Path folder;
    private static KeyStore store;

    @BeforeAll
    static void createCertificates() throws Exception {
        newKey("authority", "-ext", "bc:c");
        newKey("other-authority", "-ext", "bc:c");
        newKey("scrutineer-1", "-signer", "authority");
        newKey("scrutineer-2", "-signer", "authority");
        newKey("false-1", "-signer", "other-authority", "-dname", "CN=scrutineer-1");
        store = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(folder.resolve("test.p12"))) {
            store.load(in, PASSWORD);
        }
    }

    private static void newKey(String alias, String... options) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", alias, "-keyalg", "EC", "-groupname", "secp256r1",
                "-keystore", folder.resolve("test.p12").toString(), "-storepass", new String(PASSWORD)));
        command.addAll(List.of(options));
        if (!command.contains("-dname")) {
            command.addAll(List.of("-dname", "CN=" + alias));
        }
        Process keytool = new ProcessBuilder(command).inheritIO().start();
        if (keytool.waitFor() != 0) {
            throw new IOException("keytool failed");
        }
    }

    private static X509Certificate certificate(String alias) throws GeneralSecurityException {
        return (X509Certificate) store.getCertificate(alias);
    }

    private static String pem(Certificate certificate) throws GeneralSecurityException {
        return "-----BEGIN CERTIFICATE-----\n"
                + Base64.getMimeEncoder().encodeToString(certificate.getEncoded())
                + "\n-----END CERTIFICATE-----\n";
    }

    /** Answer signed with the key of the alias. */
    private static SignedAnswer signedBy(String alias) throws GeneralSecurityException {
        Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign((PrivateKey) store.getKey(alias, PASSWORD));
        signature.update(PAYLOAD);
        return new SignedAnswer(PAYLOAD, signature.sign(), pem(certificate(alias)));
    }

    private static void assertRefused(SignedAnswer answer) {
        assertThrows(GeneralSecurityException.class, () -> answer.verify("scrutineer-1", certificate("authority")));
    }

    @Test
    void rightSignatureIsAccepted() throws Exception {
        SignedAnswer answer = signedBy("scrutineer-1");

        assertDoesNotThrow(() -> answer.verify("scrutineer-1", certificate("authority")));
    }

    @Test
    void changedContentIsRefused() throws Exception {
        SignedAnswer answer = signedBy("scrutineer-1");

        assertRefused(new SignedAnswer("{}".getBytes(StandardCharsets.UTF_8), answer.signature(), answer.certificate()));
        assertRefused(new SignedAnswer(answer.payload(), answer.signature(), null));
    }

    @Test
    void anotherNodeOrAuthorityIsRefused() throws Exception {
        assertRefused(signedBy("scrutineer-2"));
        assertRefused(signedBy("false-1"));
    }
}
