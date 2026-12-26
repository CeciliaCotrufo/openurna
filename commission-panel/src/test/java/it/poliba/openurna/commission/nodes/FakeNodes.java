package it.poliba.openurna.commission.nodes;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.SealHashPayload;

import java.io.IOException;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;

/**
 * Three scrutineer nodes with the agreed REST API and real keys (threshold 2). The tests
 * change their status and their answers.
 */
public class FakeNodes implements AutoCloseable {

    /** Secret polynomials a + b*x of the three nodes. */
    private static final int[][] POLYNOMIALS = {{11, 5}, {23, 7}, {31, 13}};

    private static final List<BigInteger> VERIFICATION_KEYS = IntStream.rangeClosed(1, 3)
            .mapToObj(x -> power(Arrays.stream(POLYNOMIALS).mapToInt(p -> p[0] + p[1] * x).sum())).toList();

    public final String[] status = {"NOT_STARTED", "NOT_STARTED", "NOT_STARTED"};
    public final DkgPublicPayload[] keys = new DkgPublicPayload[3];
    /** Answers to GET /seal: null until the node receives the SEAL. */
    public final SealHashPayload[] seals = new SealHashPayload[3];
    /** Bodies of the POST /dkg received by all the nodes. */
    public final List<String> started = new ArrayList<>();
    public int startAnswer = 202;

    private final List<HttpServer> servers = new ArrayList<>();

    public FakeNodes() throws IOException {
        for (int i = 0; i < 3; i++) {
            int node = i;
            keys[node] = key(node + 1, "demo-2026", power(11 + 23 + 31));
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/", exchange -> answer(exchange, node));
            server.start();
            servers.add(server);
        }
    }

    static BigInteger power(int exponent) {
        return G.modPow(BigInteger.valueOf(exponent), P);
    }

    static DkgPublicPayload key(int index, String electionId, BigInteger electionKey) {
        int[] polynomial = POLYNOMIALS[index - 1];
        return new DkgPublicPayload(electionId, 2, index, electionKey, VERIFICATION_KEYS.get(index - 1),
                List.of(power(polynomial[0]), power(polynomial[1])));
    }

    public List<String> addresses() {
        return servers.stream().map(server -> "http://localhost:" + server.getAddress().getPort()).toList();
    }

    public void allCompleted() {
        Arrays.fill(status, "COMPLETED");
    }

    void stop(int node) {
        servers.get(node).stop(0);
    }

    private synchronized void answer(HttpExchange exchange, int node) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (exchange.getRequestMethod().equals("POST")) {
            started.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            send(exchange, startAnswer, new byte[0]);
        } else if (path.equals("/dkg/demo-2026")) {
            send(exchange, 200, ("{\"status\":\"" + status[node] + "\"}").getBytes(StandardCharsets.UTF_8));
        } else if (path.equals("/dkg/demo-2026/public") && status[node].equals("COMPLETED")) {
            sendSigned(exchange, keys[node]);
        } else if (path.equals("/seal/demo-2026") && seals[node] != null) {
            sendSigned(exchange, seals[node]);
        } else if (path.equals("/decryption/demo-2026")) {
            send(exchange, 200, "{\"status\":\"WAITING_CONFIRMATION\"}".getBytes(StandardCharsets.UTF_8));
        } else {
            send(exchange, 404, new byte[0]);
        }
    }

    private static void sendSigned(HttpExchange exchange, Object payload) throws IOException {
        send(exchange, 200, BulletinJson.write(new SignedAnswer(BulletinJson.write(payload), new byte[0], null)));
    }

    private static void send(HttpExchange exchange, int status, byte[] body) throws IOException {
        try (exchange) {
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
        }
    }

    @Override
    public void close() {
        servers.forEach(server -> server.stop(0));
    }
}
