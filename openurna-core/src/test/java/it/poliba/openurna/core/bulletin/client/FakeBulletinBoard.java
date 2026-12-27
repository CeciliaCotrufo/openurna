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
import java.util.stream.Collectors;
import java.util.stream.IntStream;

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
        server.createContext("/entries", this::handle);
        server.start();
    }

    public String address() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private synchronized void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (exchange.getRequestMethod().equals("POST")) {
                post(exchange);
            } else if (exchange.getRequestURI().getPath().equals("/entries")) {
                page(exchange);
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
                send(exchange, json(i));
                return;
            }
        }
        exchange.sendResponseHeaders(404, -1);
    }

    /** The board decides how many entries it returns: here at most two. */
    private void page(HttpExchange exchange) throws IOException {
        int from = Integer.parseInt(exchange.getRequestURI().getQuery().replaceAll("^from=(\\d+)&.*", "$1"));
        send(exchange, IntStream.range(from, Math.min(from + 2, entries.size()))
                .mapToObj(this::json).collect(Collectors.joining(",", "[", "]")));
    }

    private String json(int sequence) {
        Received entry = entries.get(sequence);
        return "{\"sequence\":%d,\"type\":\"%s\",\"payload\":\"%s\",\"sender\":\"test\",\"hash\":\"hash-%d\"}"
                .formatted(sequence, entry.type(), Base64.getEncoder().encodeToString(entry.json()), sequence);
    }

    private static void send(HttpExchange exchange, String json) throws IOException {
        byte[] answer = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, answer.length);
        exchange.getResponseBody().write(answer);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
