package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.client.PublishedEntry;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

/**
 * Reads the bulletin board from its REST API.
 *
 * @param address for example {@code https://bulletin-board:8083}
 */
record HttpBoardSource(String address, HttpClient http) implements BoardSource {

    private static final int PAGE_SIZE = 100;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Override
    public List<EntryRecord> page(long from) {
        HttpRequest request = HttpRequest.newBuilder(
                URI.create(address + "/entries?from=" + from + "&limit=" + PAGE_SIZE)).timeout(TIMEOUT).build();
        try {
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new UnreachableException("The board answered " + response.statusCode(), null);
            }
            return Stream.of(BulletinJson.read(response.body(), PublishedEntry[].class))
                    .map(PublishedEntry::toRecord)
                    .toList();
        } catch (IOException | JacksonException e) {
            throw new UnreachableException("The board does not answer", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UnreachableException("Interrupted", e);
        }
    }
}
