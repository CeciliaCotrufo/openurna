package it.poliba.openurna.rnf;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BoardEntry;
import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import it.poliba.openurna.core.bulletin.client.HttpBulletinBoard;
import it.poliba.openurna.core.bulletin.payload.BallotBoxKey;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ResultPayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BallotEncryptor;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.HomomorphicTally;
import org.bouncycastle.crypto.CryptoException;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.engines.RSABlindedEngine;
import org.bouncycastle.crypto.signers.PSSSigner;
import org.bouncycastle.crypto.util.PrivateKeyFactory;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Prepares and closes the election of the RNF tests, in place of the commission panel and of the
 * identity server: it uses their certificates of the local tests and signs the tokens by itself.
 * The ballot boxes, the bulletin board and the scrutineer nodes are the real ones.
 */
public final class RnfElection {

    private static final String ELECTION = "prova-rnf";
    private static final String BOARD = "https://bulletin-board:8083";
    private static final int THRESHOLD = 2;
    private static final int FORGED = 100;
    private static final Pattern RECEIPT = Pattern.compile("msg=\"?([0-9a-f]{64})\\b");
    private static final SecureRandom RANDOM = new SecureRandom();

    private record DkgRequest(String electionId, int threshold, String attemptId) {
    }

    private record Status(String status) {
    }

    private record Answer(byte[] payload, byte[] signature, String certificate) {
    }

    private record Confirmation(String password) {
    }

    private record Replica(int entries, String lastHash, Instant lastCheck, Map<String, String> problems) {
    }

    private final HttpBulletinBoard panel;
    private final HttpBulletinBoard identity;
    private final HttpClient http;

    private RnfElection() throws IOException {
        Path panelFolder = certificatesOf("commission-panel");
        panel = HttpBulletinBoard.connect(BOARD, panelFolder.toString());
        identity = HttpBulletinBoard.connect(BOARD, certificatesOf("identity-server").toString());
        http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .sslContext(new ComponentCertificates(panelFolder).sslContext()).build();
    }

    /** The files of a component with the names that it sees inside its container. */
    private static Path certificatesOf(String component) throws IOException {
        Path folder = Files.createTempDirectory("certs");
        Path all = Path.of("/certs");
        Files.copy(all.resolve("ca.crt"), folder.resolve("ca.crt"));
        for (String kind : List.of("crt", "key")) {
            Files.copy(all.resolve(component + "." + kind), folder.resolve("node." + kind));
            Files.copy(all.resolve(component + ".sign." + kind), folder.resolve("sign." + kind));
        }
        return folder;
    }

    public static void main(String[] args) throws Exception {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        RnfElection election = new RnfElection();
        switch (args[0]) {
            case "prepara" -> election.prepare(Integer.parseInt(args[1]), Integer.parseInt(args[2]),
                    Integer.parseInt(args[3]));
            case "chiudi" -> election.close();
            case "scrutinio" -> election.tally();
            case "attendi-allarme" -> election.awaitAlarm(true);
            case "attendi-accordo" -> election.awaitAlarm(false);
            default -> throw new IllegalArgumentException("Unknown command " + args[0]);
        }
    }

    // --- before the vote

    private void prepare(int load, int doubles, int failure) throws Exception {
        ElectionKeys keys = generateKey();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(3072);
        KeyPair tokenKey = generator.generateKeyPair();
        KeyPair wrongKey = generator.generateKeyPair();

        ComponentCertificates all = new ComponentCertificates(Path.of("/certs/public"));
        List<BallotBoxKey> boxes = List.of("ballot-box-1", "ballot-box-2").stream()
                .map(name -> new BallotBoxKey(name, all.signingCertificate(name).getPublicKey().getEncoded()))
                .toList();
        ElectionConfig config = config();
        panel.publish(EntryType.CONFIG,
                ConfigPayload.complete(config, tokenKey.getPublic().getEncoded(), keys, boxes));
        panel.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.OPEN));
        identity.publish(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, load + doubles + failure, false));

        System.out.println("Elezione aperta: 3 liste, 10 opzioni. Creo i voti cifrati...");
        List<String> options = config.options().stream().map(BallotOption::id).toList();
        BallotEncryptor encryptor = new BallotEncryptor(ELECTION, options, keys.electionKey());
        IntFunction<String> vote = i -> vote(encryptor, options, i, token(tokenKey));
        write("carico.json", load, vote);
        write("guasto.json", failure, vote);
        write("doppio.json", doubles, i -> {
            VotingToken token = token(tokenKey);
            // Two different choices with the same token
            return "[" + quoted(vote(encryptor, options, i, token)) + ","
                    + quoted(vote(encryptor, options, i + 1, token)) + "]";
        }, false);
        write("falsi.json", FORGED, i -> vote(encryptor, options, i, forged(i, tokenKey, wrongKey)));
        System.out.println("Pronti: " + load + " voti per il carico, " + doubles + " coppie per il doppio voto, "
                + FORGED + " gettoni falsi, " + failure + " voti per il guasto.");
    }

    private static ElectionConfig config() {
        List<ElectoralList> lists = IntStream.rangeClosed(1, 3).mapToObj(list -> new ElectoralList("L" + list,
                "Lista " + list, List.of(new Candidate("C1", "Candidato 1"), new Candidate("C2", "Candidato 2"))))
                .toList();
        return new ElectionConfig(ELECTION, "Prova degli obiettivi", List.of("DEI"), lists, 3,
                Instant.now(), Instant.now().plus(Duration.ofDays(1)), "LIST_WITH_PREFERENCE");
    }

    private ElectionKeys generateKey() throws Exception {
        DkgRequest request = new DkgRequest(ELECTION, THRESHOLD, UUID.randomUUID().toString());
        for (int node = 1; node <= 3; node++) {
            requireSuccess(post(node, "/dkg", request));
        }
        await("la chiave degli scrutatori", Duration.ofMinutes(1), () -> IntStream.rangeClosed(1, 3)
                .allMatch(node -> read(get(node, "/dkg/" + ELECTION), Status.class).status().equals("COMPLETED")));
        List<ScrutineerKey> scrutineers = new ArrayList<>();
        DkgPublicPayload payload = null;
        for (int node = 1; node <= 3; node++) {
            Answer answer = read(get(node, "/dkg/" + ELECTION + "/public"), Answer.class);
            payload = BulletinJson.read(answer.payload(), DkgPublicPayload.class);
            scrutineers.add(new ScrutineerKey(node, payload.verificationKey(), payload.commitments(),
                    answer.certificate()));
        }
        ElectionKeys keys = new ElectionKeys(payload.electionKey(), THRESHOLD, scrutineers);
        if (!keys.areConsistent()) {
            throw new IllegalStateException("The keys of the scrutineers do not match");
        }
        return keys;
    }

    private static String vote(BallotEncryptor encryptor, List<String> options, int i, VotingToken token) {
        EncryptedBallot ballot = encryptor.encrypt(options.get(i % options.size()), token.value());
        return new String(BulletinJson.write(new VotePayload(ballot, token)), StandardCharsets.UTF_8);
    }

    private static VotingToken token(KeyPair key) {
        byte[] value = randomBytes(VotingToken.VALUE_BYTES);
        return new VotingToken(value, sign(value, key));
    }

    /** In turn: a random signature, one made with another key, a real one moved to another token. */
    private static VotingToken forged(int i, KeyPair key, KeyPair wrongKey) {
        byte[] value = randomBytes(VotingToken.VALUE_BYTES);
        return switch (i % 3) {
            case 0 -> new VotingToken(value, randomBytes(VotingToken.SIGNATURE_BYTES));
            case 1 -> new VotingToken(value, sign(value, wrongKey));
            default -> new VotingToken(value, token(key).signature());
        };
    }

    /** The same signature that the student gets after removing the blinding (RFC 9474). */
    private static byte[] sign(byte[] value, KeyPair key) {
        try {
            PSSSigner signer = new PSSSigner(new RSABlindedEngine(), new SHA384Digest(), 48);
            signer.init(true, PrivateKeyFactory.createKey(key.getPrivate().getEncoded()));
            signer.update(value, 0, value.length);
            return signer.generateSignature();
        } catch (IOException | CryptoException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static void write(String file, int count, IntFunction<String> item) throws IOException {
        write(file, count, item, true);
    }

    private static void write(String file, int count, IntFunction<String> item, boolean quote) throws IOException {
        List<String> items = IntStream.range(0, count).parallel().mapToObj(item)
                .map(json -> quote ? quoted(json) : json).toList();
        Files.writeString(Path.of(file), "[" + String.join(",\n", items) + "]");
    }

    private static String quoted(String json) {
        return new String(BulletinJson.write(json), StandardCharsets.UTF_8);
    }

    // --- after the vote

    private void close() throws Exception {
        int issued = panel.latest(EntryType.ISSUED_COUNT).orElseThrow().read(IssuedCountPayload.class).count();
        panel.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.CLOSED));
        identity.publish(EntryType.ISSUED_COUNT, new IssuedCountPayload(ELECTION, issued, true));
        long start = System.nanoTime();
        await("il sigillo dell'urna", Duration.ofMinutes(30), () -> panel.latest(EntryType.SEAL).isPresent());
        System.out.println("Bacheca sigillata dopo " + seconds(start) + " s dalla chiusura.");

        Set<String> published = new HashSet<>();
        int votes = 0;
        for (BoardEntry entry : panel.entriesFrom(0)) {
            if (entry.type() == EntryType.VOTE) {
                VotePayload vote = entry.read(VotePayload.class);
                published.add(vote.ballot().receiptHash());
                votes++;
            }
        }
        int receipts = 0;
        int lost = 0;
        for (String file : List.of("carico", "doppio", "guasto")) {
            Path log = Path.of("ricevute-" + file + ".log");
            for (String line : Files.exists(log) ? Files.readAllLines(log) : List.<String>of()) {
                Matcher receipt = RECEIPT.matcher(line);
                if (receipt.find()) {
                    receipts++;
                    lost += published.contains(receipt.group(1)) ? 0 : 1;
                }
            }
        }
        String text = """
                Schede rilasciate: %d
                Voti sulla bacheca: %d
                Ricevute date agli studenti: %d
                Ricevute senza voto sulla bacheca (deve essere 0): %d
                Obiettivo RNF3 (voti non più delle schede) e RNF5 (nessun voto perso): %s
                """.formatted(issued, votes, receipts, lost,
                votes <= issued && lost == 0 && receipts == votes ? "RAGGIUNTO" : "NON RAGGIUNTO");
        System.out.print(text);
        Files.writeString(Path.of("risultati/conteggi.txt"), text);
    }

    /** Only the nodes 1 and 2 decrypt: the third one can be off. */
    private void tally() throws Exception {
        String seal = panel.latest(EntryType.SEAL).orElseThrow().hash();
        panel.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.TALLYING));
        for (int node = 1; node <= THRESHOLD; node++) {
            int current = node;
            await("lo scrutatore " + node, Duration.ofMinutes(3), () ->
                    read(get(current, "/decryption/" + ELECTION), Status.class).status().equals("WAITING_CONFIRMATION"));
            requireSuccess(post(node, "/decryption/" + ELECTION + "/confirmation",
                    new Confirmation(System.getenv("SCRUTINEER_" + node + "_PASSWORD"))));
        }
        long start = System.nanoTime();
        await("le decifrature", Duration.ofMinutes(60), () -> partials().size() == THRESHOLD);
        System.out.println("Decifrature di 2 scrutatori su 3 pronte dopo " + seconds(start) + " s.");

        List<EncryptedBallot> ballots = panel.entriesFrom(0).stream()
                .filter(entry -> entry.type() == EntryType.VOTE)
                .map(entry -> entry.read(VotePayload.class).ballot()).toList();
        ElectionConfig config = panel.latest(EntryType.CONFIG).orElseThrow().read(ConfigPayload.class).election();
        panel.publish(EntryType.RESULT, new ResultPayload(ELECTION, HomomorphicTally.count(config, ballots, partials())));
        panel.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload(ELECTION, ElectionPhase.PUBLISHED));
        System.out.println("Risultato pubblicato. Impronta di chiusura: " + seal);
    }

    private List<PartialDecryptionPayload> partials() {
        long seal = panel.latest(EntryType.SEAL).orElseThrow().sequence();
        return panel.entriesFrom(seal).stream()
                .filter(entry -> entry.type() == EntryType.PARTIAL_DECRYPTION)
                .map(entry -> entry.read(PartialDecryptionPayload.class)).toList();
    }

    // --- tampering

    /** Waits until all the nodes report a problem of the board, or until none does any more. */
    private void awaitAlarm(boolean alarm) throws Exception {
        long start = System.nanoTime();
        boolean[] done = new boolean[4];
        await(alarm ? "l'allarme dei nodi" : "l'accordo dei nodi", Duration.ofMinutes(12), () -> {
            boolean all = true;
            for (int node = 1; node <= 3; node++) {
                String problem = read(get(node, "/replica"), Replica.class).problems().get("bulletin-board");
                if (!done[node] && (problem != null) == alarm) {
                    done[node] = true;
                    if (alarm) {
                        System.out.println("  nodo " + node + " dopo " + seconds(start) + " s: " + problem);
                    }
                }
                all &= done[node];
            }
            return all;
        });
        if (alarm) {
            long last = seconds(start);
            System.out.println("Segnalata da tutti i nodi dopo " + last + " s. Obiettivo RNF2 (entro 300 s): "
                    + (last <= 300 ? "RAGGIUNTO" : "NON RAGGIUNTO"));
        }
    }

    // --- helpers

    private static long seconds(long start) {
        return Duration.ofNanos(System.nanoTime() - start).toSeconds();
    }

    private static void await(String what, Duration limit, BooleanSupplier condition) throws InterruptedException {
        Instant end = Instant.now().plus(limit);
        while (!condition.getAsBoolean()) {
            if (Instant.now().isAfter(end)) {
                throw new IllegalStateException("Tempo scaduto: " + what);
            }
            Thread.sleep(1000);
        }
    }

    private HttpResponse<byte[]> get(int node, String path) {
        return send(HttpRequest.newBuilder(address(node, path)).GET());
    }

    private HttpResponse<byte[]> post(int node, String path, Object body) {
        return send(HttpRequest.newBuilder(address(node, path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(BulletinJson.write(body))));
    }

    private static URI address(int node, String path) {
        return URI.create("https://scrutineer-" + node + ":8084" + path);
    }

    private HttpResponse<byte[]> send(HttpRequest.Builder request) {
        try {
            return http.send(request.timeout(Duration.ofSeconds(30)).build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("Uno scrutatore non risponde", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static <T> T read(HttpResponse<byte[]> response, Class<T> type) {
        requireSuccess(response);
        return BulletinJson.read(response.body(), type);
    }

    private static void requireSuccess(HttpResponse<byte[]> response) {
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException(response.uri() + " ha risposto " + response.statusCode() + " "
                    + new String(response.body(), StandardCharsets.UTF_8));
        }
    }
}
