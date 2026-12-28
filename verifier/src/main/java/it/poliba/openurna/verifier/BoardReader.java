package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import tools.jackson.core.JacksonException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Downloads the whole bulletin board, one page at a time. No login is needed. The client of
 * the other components is not used because it does not return the fields of the chain.
 */
public final class BoardReader {

    private static final int PAGE_SIZE = 100;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    /** An entry as returned by the board: the content is in Base64. */
    private record PublishedEntry(EntryType type, long sequence, String previousHash, Instant timestamp,
                                  byte[] payload, String sender, String senderSignature,
                                  String hash, String signature) {

        private PublishedEntry {
            Stream.of(type, previousHash, timestamp, payload, sender, senderSignature, hash, signature)
                    .forEach(Objects::requireNonNull);
        }

        EntryRecord toRecord() {
            return new EntryRecord(type, sequence, previousHash, timestamp,
                    new String(payload, StandardCharsets.UTF_8), sender, senderSignature, hash, signature);
        }
    }

    private final String address;
    private final HttpClient http;

    /** Without TLS, only for the local tests. */
    public BoardReader(String address) {
        this(address, newClient());
    }

    /** @param tls trusts the authority of the project, unknown to Java */
    public BoardReader(String address, SSLContext tls) {
        this(address, newClient().sslContext(tls));
    }

    private BoardReader(String address, HttpClient.Builder http) {
        this.address = address.replaceAll("/+$", "");
        this.http = http.build();
    }

    private static HttpClient.Builder newClient() {
        return HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT);
    }

    public List<EntryRecord> readAll() {
        List<EntryRecord> records = new ArrayList<>();
        PublishedEntry[] page;
        do {
            page = readPage(records.size());
            for (PublishedEntry entry : page) {
                records.add(entry.toRecord());
            }
        } while (page.length > 0);
        return records;
    }

    private PublishedEntry[] readPage(int from) {
        HttpRequest request = HttpRequest.newBuilder(
                URI.create(address + "/entries?from=" + from + "&limit=" + PAGE_SIZE)).timeout(TIMEOUT).build();
        try {
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new VerificationStoppedException("la bacheca ha risposto " + response.statusCode());
            }
            return BulletinJson.read(response.body(), PublishedEntry[].class);
        } catch (SSLException e) {
            throw new VerificationStoppedException("la connessione con " + address + " non è sicura: "
                    + "il certificato non è della nostra autorità");
        } catch (IOException e) {
            throw new VerificationStoppedException("la bacheca non risponde a " + address);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new VerificationStoppedException("lettura interrotta");
        } catch (JacksonException e) {
            throw new VerificationStoppedException("la risposta della bacheca non è leggibile");
        }
    }
}
