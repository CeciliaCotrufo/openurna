package it.poliba.openurna.bulletin;

import com.sun.net.httpserver.HttpServer;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScrutineerNodeNotifierTest {

    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private volatile int status = 200;

    private HttpServer node;
    private ScrutineerNodeNotifier notifier;

    @BeforeEach
    void startTheNode() throws IOException {
        node = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        node.createContext("/replica/entries", exchange -> {
            received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        node.start();
        notifier = new ScrutineerNodeNotifier("http://localhost:" + node.getAddress().getPort(),
                HttpClient.newHttpClient(), Duration.ofMillis(50));
    }

    @AfterEach
    void stopTheNode() {
        node.stop(0);
    }

    @Test
    void theNodeReceivesTheEntriesInOrder() throws InterruptedException {
        notifier.onNewEntry(entry(1));
        notifier.onNewEntry(entry(2));
        assertTrue(next().contains("\"sequence\":1"));
        assertTrue(next().contains("\"sequence\":2"));
    }

    @Test
    void anEntryIsSentAgainUntilTheNodeWorks() throws InterruptedException {
        status = 503;
        notifier.onNewEntry(entry(1));
        notifier.onNewEntry(entry(2));
        String first = next();
        assertEquals(first, next());

        status = 200;
        String last = next();
        while (last.equals(first)) {
            last = next();
        }
        assertTrue(last.contains("\"sequence\":2"));
    }

    @Test
    void aRefusedEntryDoesNotBlockTheOthers() throws InterruptedException {
        status = 409;
        notifier.onNewEntry(entry(1));
        notifier.onNewEntry(entry(2));
        assertTrue(next().contains("\"sequence\":1"));
        assertTrue(next().contains("\"sequence\":2"));
    }

    private String next() throws InterruptedException {
        String body = received.poll(5, TimeUnit.SECONDS);
        assertTrue(body != null, "The node did not receive the entry");
        return body;
    }

    private static EntryRecord entry(long sequence) {
        return new EntryRecord(EntryType.PHASE_CHANGE, sequence, "previous", Instant.EPOCH, "{}",
                "commission-panel", "signature", "hash", "signature");
    }
}