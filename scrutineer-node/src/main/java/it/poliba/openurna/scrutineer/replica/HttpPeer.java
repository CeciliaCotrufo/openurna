package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.crypto.EcdsaSigner;
import it.poliba.openurna.scrutineer.dkg.SignedAnswer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.PublicKey;
import java.time.Duration;
import java.util.Optional;

/**
 * Reads the copy of another scrutineer node from its REST API.
 *
 * @param address for example {@code https://scrutineer-2:8084}
 * @param key     signing key of that node; null to skip the signature, only in the local tests
 */
record HttpPeer(String name, String address, HttpClient http, PublicKey key) implements Peer {

    private static final Logger LOG = LoggerFactory.getLogger(HttpPeer.class);

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Override
    public Optional<String> hashAt(long sequence) {
        HttpRequest request = HttpRequest.newBuilder(
                URI.create(address + "/replica/hashes/" + sequence)).timeout(TIMEOUT).build();
        try {
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            return response.statusCode() == 200
                    ? open(BulletinJson.read(response.body(), SignedAnswer.class), sequence) : Optional.empty();
        } catch (IOException | JacksonException e) {
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private Optional<String> open(SignedAnswer answer, long sequence) {
        if (key != null && (answer.signature() == null
                || !EcdsaSigner.verify(key, answer.payload(), answer.signature()))) {
            LOG.error("The answer of {} is not signed by it", name);
            return Optional.empty();
        }
        EntryHash entry = BulletinJson.read(answer.payload(), EntryHash.class);
        return entry.sequence() == sequence ? Optional.of(entry.hash()) : Optional.empty();
    }
}
