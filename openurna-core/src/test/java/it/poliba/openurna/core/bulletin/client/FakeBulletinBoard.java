package it.poliba.openurna.core.bulletin.client;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import it.poliba.openurna.core.bulletin.EntryType;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Small HTTP server that answers like the bulletin board, with the fields of its API used by the client.
 * The same content is stored only once.
 */
public final class FakeBulletinBoard implements AutoCloseable {

    /** An entry received by the board, with the signature of the sender or null. */
    public record Received(EntryType type, byte[] json, String signature) {
    }

    public final List<Received> entries = new ArrayList<>();
    /** When not 0, every POST is answered with this status and nothing is stored. */
    public volatile int refuseWith;

    private final HttpServer server;

    /** @param port 0 for any free port */
    public FakeBulletinBoard(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", port), 0);
        server.createContext("/entries/", this::handle);
        server.start();
    }

    public String address() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private synchronized void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (exchange.getRequestMethod().equals("POST")) {
                post(exchange);
            } else {
                latest(exchange);
            }
        }
    }

    private void post(HttpExchange exchange) throws IOException {
        if (refuseWith != 0) {
            exchange.sendResponseHeaders(refuseWith, -1);
            return;
        }
        String path = exchange.getRequestURI().getPath();
        EntryType type = EntryType.valueOf(path.substring(path.lastIndexOf('/') + 1));
        byte[] json = exchange.getRequestBody().readAllBytes();
        if (entries.stream().noneMatch(entry -> entry.type() == type && Arrays.equals(entry.json(), json))) {
            entries.add(new Received(type, json, exchange.getRequestHeaders().getFirst(SenderSignature.HEADER)));
        }
        exchange.sendResponseHeaders(201, -1);
    }

    private void latest(HttpExchange exchange) throws IOException {
        EntryType type = EntryType.valueOf(exchange.getRequestURI().getQuery().substring("type=".length()));
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).type() == type) {
                String payload = Base64.getEncoder().encodeToString(entries.get(i).json());
                byte[] answer = "{\"sequence\":%d,\"type\":\"%s\",\"payload\":\"%s\",\"hash\":\"\"}"
                        .formatted(i, type, payload).getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, answer.length);
                exchange.getResponseBody().write(answer);
                return;
            }
        }
        exchange.sendResponseHeaders(404, -1);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
