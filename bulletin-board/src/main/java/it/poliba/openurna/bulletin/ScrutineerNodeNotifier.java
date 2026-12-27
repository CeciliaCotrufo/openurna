package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Sends the new entries to one scrutineer node (RF6). It is the local representative of a remote
 * observer: the entries wait in a queue, so a slow or stopped node does not slow down the board.
 */
class ScrutineerNodeNotifier implements EntryObserver {

    private static final Logger LOG = LoggerFactory.getLogger(ScrutineerNodeNotifier.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    /** Beyond this the node was stopped for a long time: it reads what it missed from the board (RF8). */
    private static final int MAX_WAITING = 1000;

    private final String address;
    private final HttpClient http;
    private final Duration retryDelay;
    private final BlockingQueue<EntryRecord> waiting = new LinkedBlockingQueue<>(MAX_WAITING);

    /** @param address for example {@code https://scrutineer-1:8084} */
    ScrutineerNodeNotifier(String address, HttpClient http, Duration retryDelay) {
        this.address = address;
        this.http = http;
        this.retryDelay = retryDelay;
        Thread.ofVirtual().name("notifier").start(this::sendWaitingEntries);
    }

    @Override
    public void onNewEntry(EntryRecord entry) {
        if (!waiting.offer(entry)) {
            LOG.warn("{} is not reading: entry {} is not notified", address, entry.sequence());
        }
    }

    private void sendWaitingEntries() {
        try {
            while (true) {
                EntryRecord entry = waiting.take();
                while (!send(entry)) {
                    Thread.sleep(retryDelay);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Returns false if the node cannot be reached now; an entry that the node refuses is not sent again. */
    private boolean send(EntryRecord entry) throws InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(address + "/replica/entries"))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(BulletinJson.write(EntryResponse.of(entry))))
                .build();
        int status;
        try {
            status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException e) {
            return false;
        }
        if (status >= 500) {
            return false;
        }
        if (status / 100 != 2) {
            LOG.warn("{} refused entry {}: {}", address, entry.sequence(), status);
        }
        return true;
    }
}