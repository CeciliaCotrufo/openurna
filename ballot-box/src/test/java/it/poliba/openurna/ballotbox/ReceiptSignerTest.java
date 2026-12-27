package it.poliba.openurna.ballotbox;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReceiptSignerTest {

    @Test
    void receiptIsSignedInTheFormatOfTheBrowser() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(256);
        KeyPair keys = generator.generateKeyPair();

        Receipt receipt = new ReceiptSigner("ballot-box-1", keys.getPrivate()).receipt("demo-2026", "ab12");

        assertEquals("ballot-box-1", receipt.signer());
        byte[] signature = Base64.getDecoder().decode(receipt.signature());
        assertEquals(64, signature.length);
        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(keys.getPublic());
        verifier.update("RECEIPT\ndemo-2026\nab12".getBytes(StandardCharsets.UTF_8));
        assertTrue(verifier.verify(signature));
    }

    @Test
    void withoutCertificatesThereIsNoSignature() {
        Receipt receipt = new ReceiptSigner("").receipt("demo-2026", "ab12");

        assertNull(receipt.signer());
        assertNull(receipt.signature());
    }
}
