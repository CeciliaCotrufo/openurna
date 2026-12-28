package it.poliba.openurna.scrutineer.replica;

import com.sun.net.httpserver.HttpServer;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.crypto.EcdsaSigner;
import it.poliba.openurna.scrutineer.dkg.SignedAnswer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HttpPeerTest {

    private final KeyPair keys = newKeys();
    private final byte[] payload = BulletinJson.write(new EntryHash(5, "hash"));

    private HttpServer node;
    private volatile SignedAnswer answer;

    private static KeyPair newKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeEach
    void startTheNode() throws IOException {
        node = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        node.createContext("/replica/hashes/", exchange -> {
            byte[] body = BulletinJson.write(answer);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        node.start();
    }

    @AfterEach
    void stopTheNode() {
        node.stop(0);
    }

    private Optional<String> ask(PublicKey key, long sequence) {
        return new HttpPeer("scrutineer-2", "http://localhost:" + node.getAddress().getPort(),
                HttpClient.newHttpClient(), key).hashAt(sequence);
    }

    @Test
    void onlyAnAnswerSignedByTheNodeIsRead() {
        answer = new SignedAnswer(payload, new EcdsaSigner(keys.getPrivate()).sign(payload), null);
        assertEquals(Optional.of("hash"), ask(keys.getPublic(), 5));
        assertEquals(Optional.empty(), ask(newKeys().getPublic(), 5));
        assertEquals(Optional.empty(), ask(keys.getPublic(), 6));

        answer = new SignedAnswer(payload, null, null);
        assertEquals(Optional.empty(), ask(keys.getPublic(), 5));
    }

    @Test
    void withoutCertificatesTheSignatureIsNotChecked() {
        answer = new SignedAnswer(payload, null, null);
        assertEquals(Optional.of("hash"), ask(null, 5));
    }
}
