package it.poliba.openurna.core.bulletin.client;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.election.ElectionPhase;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.security.PrivateKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Client of the REST API of the bulletin board.
 */
public final class HttpBulletinBoard implements BulletinBoard {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    /** Entries asked with one request; the board may return fewer. */
    private static final int PAGE = 100;

    private final HttpClient http;
    private final String address;
    private final PrivateKey signingKey;

    private HttpBulletinBoard(String address, HttpClient.Builder http, PrivateKey signingKey) {
        this.address = address;
        this.http = http.connectTimeout(TIMEOUT).build();
        this.signingKey = signingKey;
    }

    /**
     * @param address            for example {@code https://bulletin-board:8083}
     * @param certificatesFolder folder with the files of this component; empty to connect without
     *                           TLS and signature, only for local tests
     */
    public static HttpBulletinBoard connect(String address, String certificatesFolder) {
        HttpClient.Builder http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1);
        if (certificatesFolder.isBlank()) {
            return new HttpBulletinBoard(address, http, null);
        }
        ComponentCertificates certificates = new ComponentCertificates(Path.of(certificatesFolder));
        return new HttpBulletinBoard(address, http.sslContext(certificates.sslContext()), certificates.signingKey());
    }

    @Override
    public void publishJson(EntryType type, byte[] json) {
        HttpRequest.Builder request = request("/entries/" + type)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json));
        if (signingKey != null) {
            request.header(SenderSignature.HEADER, SenderSignature.of(type, json, signingKey));
        }
        send(request);
    }

    /** A PHASE_CHANGE that comes before CONFIG belongs to a previous election. */
    @Override
    public Optional<PublishedElection> currentElection() {
        return latest(EntryType.CONFIG).map(entry -> {
            ElectionPhase phase = latest(EntryType.PHASE_CHANGE)
                    .filter(change -> change.sequence() > entry.sequence())
                    .map(change -> change.read(PhaseChangePayload.class).phase())
                    .orElse(ElectionPhase.CONFIGURING);
            return new PublishedElection(entry.read(ConfigPayload.class), phase);
        });
    }

    @Override
    public Optional<BoardEntry> latest(EntryType type) {
        HttpResponse<byte[]> response = send(request("/entries/latest?type=" + type).GET());
        return response.statusCode() == 200 ? Optional.of(read(response.body(), BoardEntry.class)) : Optional.empty();
    }

    /** Asks one page after the other, until the board has nothing more. */
    @Override
    public List<BoardEntry> entriesFrom(long sequence) {
        List<BoardEntry> entries = new ArrayList<>();
        long next = sequence;
        while (true) {
            HttpResponse<byte[]> response = send(request("/entries?from=" + next + "&limit=" + PAGE).GET());
            if (response.statusCode() != 200) {
                return entries;
            }
            BoardEntry[] page = read(response.body(), BoardEntry[].class);
            if (page.length == 0) {
                return entries;
            }
            if (page[0].sequence() != next) {
                throw BulletinBoardException.unavailable("entry " + next + " is missing", null);
            }
            entries.addAll(List.of(page));
            next = page[page.length - 1].sequence() + 1;
        }
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(address + path)).timeout(TIMEOUT);
    }

    /** Returns only successful answers, and 404 for a GET: that entry does not exist yet. */
    private HttpResponse<byte[]> send(HttpRequest.Builder builder) {
        HttpRequest request = builder.build();
        HttpResponse<byte[]> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw BulletinBoardException.unavailable("no answer", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BulletinBoardException.unavailable("interrupted", e);
        }
        int status = response.statusCode();
        if (status >= 500) {
            throw BulletinBoardException.unavailable("status " + status, null);
        }
        if (status / 100 != 2 && !(status == 404 && request.method().equals("GET"))) {
            throw BulletinBoardException.refused(status);
        }
        return response;
    }

    private static <T> T read(byte[] json, Class<T> type) {
        try {
            return BulletinJson.read(json, type);
        } catch (JacksonException e) {
            throw BulletinBoardException.unavailable("unreadable answer", e);
        }
    }
}
