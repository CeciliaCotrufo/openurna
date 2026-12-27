package it.poliba.openurna.verifier;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The whole program against a server that answers like the board, in pages of three entries. */
class VerifierApplicationTest {

    private static final int PAGE_SIZE = 3;

    @TempDir
    Path folder;

    private List<EntryRecord> records;
    private HttpServer server;
    private HttpServer secureServer;

    @BeforeEach
    void start() throws Exception {
        SampleElection sample = new SampleElection().complete();
        sample.certificatesIn(folder);
        records = sample.records();
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        HttpsServer secure = HttpsServer.create(new InetSocketAddress("localhost", 0), 0);
        secure.setHttpsConfigurator(new HttpsConfigurator(sample.boardTls()));
        secureServer = secure;
        for (HttpServer each : List.of(server, secureServer)) {
            answerLikeTheBoard(each);
        }
    }

    private void answerLikeTheBoard(HttpServer server) {
        server.createContext("/entries", exchange -> {
            try (exchange) {
                int from = Integer.parseInt(exchange.getRequestURI().getQuery().replaceAll("^from=(\\d+)&.*", "$1"));
                byte[] page = BulletinJson.write(records.stream().skip(from).limit(PAGE_SIZE)
                        .map(VerifierApplicationTest::toJson).toList());
                exchange.sendResponseHeaders(200, page.length);
                exchange.getResponseBody().write(page);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
        secureServer.stop(0);
    }

    private static Map<String, Object> toJson(EntryRecord record) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("type", record.type());
        json.put("sequence", record.sequence());
        json.put("previousHash", record.previousHash());
        json.put("timestamp", record.timestamp());
        json.put("payload", record.payloadJson().getBytes(StandardCharsets.UTF_8));
        json.put("sender", record.sender());
        json.put("senderSignature", record.senderSignature());
        json.put("hash", record.hash());
        json.put("signature", record.signature());
        return json;
    }

    private String address() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    /** What the program prints, with its exit code. */
    private String run(String... args) {
        PrintStream original = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        System.setOut(new PrintStream(output, true, StandardCharsets.UTF_8));
        try {
            int code = VerifierApplication.run(args);
            return output.toString(StandardCharsets.UTF_8) + "exit " + code;
        } finally {
            System.setOut(original);
        }
    }

    @Test
    void withTheCertificatesEveryCheckIsExecuted() {
        String report = run(address(), folder.toString());

        assertTrue(report.endsWith("exit 0"), report);
        assertTrue(report.contains("Verifica riuscita"), report);
        assertFalse(report.contains("NON ESEGUITO"), report);
        assertFalse(report.contains("ATTENZIONE"), report);
    }

    @Test
    void theBoardIsReadWithTlsOnlyIfItIsOfOurAuthority(@TempDir Path other) throws Exception {
        String address = "https://localhost:" + secureServer.getAddress().getPort();
        assertTrue(run(address, folder.toString()).endsWith("exit 0"));

        new SampleElection().certificatesIn(other);
        assertEquals("exit 2", run(address, other.toString()));
    }

    @Test
    void insecureOptionIsWrittenInTheReport() {
        String report = run("--insecure", address());

        assertTrue(report.contains("[NON ESEGUITO] Firme delle voci"), report);
        assertTrue(report.contains("LE FIRME NON SONO STATE CONTROLLATE"), report);
        assertTrue(report.endsWith("exit 3"), report);
    }

    @Test
    void exitCodeTellsTheOutcome() {
        records.remove(4);
        assertTrue(run("--insecure", address()).endsWith("exit 1"));

        records.clear();
        assertTrue(run("--insecure", address()).endsWith("exit 2"));

        server.stop(0);
        assertTrue(run("--insecure", address()).endsWith("exit 2"));
    }

    @Test
    void withoutCertificatesTheOptionIsRequired() {
        assertEquals("exit 2", run());
        assertEquals("exit 2", run(address()));
        assertEquals("exit 2", run("--insecure"));
        assertTrue(run(address(), folder.resolve("missing").toString()).endsWith("exit 2"));
        assertEquals("exit 2", run("--insecure", "non un indirizzo"));
    }
}
