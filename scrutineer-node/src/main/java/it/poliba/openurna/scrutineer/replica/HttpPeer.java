package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * Reads the copy of another scrutineer node from its REST API.
 *
 * @param address for example {@code https://scrutineer-2:8084}
 */
record HttpPeer(String name, String address, HttpClient http) implements Peer {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Override
    public Optional<String> hashAt(long sequence) {
        HttpRequest request = HttpRequest.newBuilder(
                URI.create(address + "/replica/hashes/" + sequence)).timeout(TIMEOUT).build();
        try {
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            return response.statusCode() == 200
                    ? Optional.of(BulletinJson.read(response.body(), EntryHash.class).hash()) : Optional.empty();
        } catch (IOException | JacksonException e) {
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
