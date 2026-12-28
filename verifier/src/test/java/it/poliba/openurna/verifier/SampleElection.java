package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.BulletinEntry;
import it.poliba.openurna.core.bulletin.EntryFactory;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.PayloadEntry;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ResultPayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BallotEncryptor;
import it.poliba.openurna.core.crypto.EcdsaSigner;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.PartialDecryptor;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.CountingRuleRegistry;
import it.poliba.openurna.core.tally.ElectionResult;
import it.poliba.openurna.core.tally.HomomorphicTally;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static it.poliba.openurna.core.crypto.GroupParameters.Q;

/**
 * Builds the board of a small election with real keys, signatures, encryption and
 * proofs: three scrutineers, two are enough to decrypt.
 */
final class SampleElection {

    static final ElectionConfig CONFIG = new ElectionConfig("demo-2026", "Consiglio DEI", List.of("DEI"),
            List.of(new ElectoralList("lista-1", "Lista A", List.of(new Candidate("candidato-1", "Mario Rossi"))),
                    new ElectoralList("lista-2", "Lista B", List.of())), 1,
            Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
    static final List<BallotOption> VOTES = List.of(new BallotOption("lista-1", "candidato-1"),
            new BallotOption("lista-1", null), new BallotOption("lista-2", null), BallotOption.BLANK);

    private static final List<String> COMPONENTS = List.of("bulletin-board", "commission-panel", "ballot-box-1",
            "identity-server", "scrutineer-1", "scrutineer-2", "scrutineer-3");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final BigInteger SECRET = randomExponent();
    private static final BigInteger SLOPE = randomExponent();
    private static final BigInteger ELECTION_KEY = G.modPow(SECRET, P);

    final List<BulletinEntry> entries = new ArrayList<>();
    final List<EncryptedBallot> ballots = new ArrayList<>();
    final Map<String, KeyPair> keys = new HashMap<>();
    private final KeyPair authorityKey = newEcKey();
    private final KeyPair tokenKey;

    SampleElection() throws GeneralSecurityException {
        for (String component : COMPONENTS) {
            keys.put(component, newEcKey());
        }
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(3072);
        tokenKey = rsa.generateKeyPair();
    }

    static KeyPair newEcKey() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(256);
        return generator.generateKeyPair();
    }

    /** TLS of a board on this computer, with a certificate of the same authority. */
    SSLContext boardTls() throws Exception {
        KeyPair key = newEcKey();
        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setKeyEntry("board", key.getPrivate(), new char[0], new Certificate[] {CertificateFactory
                .getInstance("X.509").generateCertificate(new ByteArrayInputStream(certify("localhost", key)))});
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(store, new char[0]);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(keyManagers.getKeyManagers(), null, null);
        return tls;
    }

    /** Writes the certificates as the verifier expects them. */
    SigningKeys certificatesIn(Path folder) throws Exception {
        Files.write(folder.resolve("ca.crt"), certify("OpenUrna Local CA", authorityKey));
        for (String component : COMPONENTS) {
            Files.write(folder.resolve(component + ".sign.crt"), certify(component, keys.get(component)));
        }
        return new SigningKeys(folder);
    }

    private byte[] certify(String name, KeyPair key) throws Exception {
        Instant now = Instant.now();
        return new JcaX509v3CertificateBuilder(new X500Name("CN=OpenUrna Local CA"), new BigInteger(64, RANDOM),
                Date.from(now.minusSeconds(60)), Date.from(now.plusSeconds(3600)), new X500Name("CN=" + name),
                key.getPublic())
                .addExtension(Extension.basicConstraints, true, new BasicConstraints(key == authorityKey))
                .build(new JcaContentSignerBuilder("SHA256withECDSA").build(authorityKey.getPrivate())).getEncoded();
    }

    /** The whole election, from the configuration to the result. */
    SampleElection complete() throws GeneralSecurityException {
        return configureAndOpen().castVotes().closeAndSeal(VOTES.size()).tally(1, 3).publishResult(result());
    }

    SampleElection configureAndOpen() {
        List<ScrutineerKey> scrutineers = IntStream.rangeClosed(1, 3)
                .mapToObj(index -> new ScrutineerKey(index, G.modPow(share(index), P), List.of(), null))
                .toList();
        add(EntryType.CONFIG, "commission-panel", new ConfigPayload(
                CONFIG, tokenKey.getPublic().getEncoded(), ELECTION_KEY, 2, scrutineers, null));
        return changePhase(ElectionPhase.OPEN);
    }

    SampleElection castVotes() throws GeneralSecurityException {
        add(EntryType.ISSUED_COUNT, "identity-server", new IssuedCountPayload("demo-2026", VOTES.size() + 1, false));
        for (BallotOption vote : VOTES) {
            addVote(vote, newToken());
        }
        return this;
    }

    SampleElection addVote(BallotOption vote, VotingToken token) {
        EncryptedBallot ballot = encrypt(vote, token);
        ballots.add(ballot);
        return add(EntryType.VOTE, "ballot-box-1", new VotePayload(ballot, token));
    }

    SampleElection closeAndSeal(int declaredVotes) {
        changePhase(ElectionPhase.CLOSED);
        add(EntryType.ISSUED_COUNT, "identity-server",
                new IssuedCountPayload("demo-2026", VOTES.size() + 1, true));
        return add(EntryType.SEAL, "ballot-box-1", new SealPayload("demo-2026", declaredVotes));
    }

    SampleElection tally(int... scrutineers) {
        String sealHash = entries.getLast().hash();
        changePhase(ElectionPhase.TALLYING);
        for (int scrutineer : scrutineers) {
            addPartial(scrutineer, sealHash, share(scrutineer));
        }
        return this;
    }

    /** Share of the private key: a point of a line, so two of them rebuild it. */
    static BigInteger share(int scrutineer) {
        return SECRET.add(SLOPE.multiply(BigInteger.valueOf(scrutineer))).mod(Q);
    }

    SampleElection addPartial(int scrutineer, String sealHash, BigInteger secretShare) {
        Map<String, ElGamalCiphertext> totals = HomomorphicTally.encryptedTotals(CONFIG, ballots);
        return add(EntryType.PARTIAL_DECRYPTION, "scrutineer-" + scrutineer,
                PartialDecryptor.decrypt("demo-2026", scrutineer, sealHash, secretShare, totals));
    }

    SampleElection publishResult(ElectionResult result) {
        add(EntryType.RESULT, "commission-panel", new ResultPayload("demo-2026", result));
        return changePhase(ElectionPhase.PUBLISHED);
    }

    static ElectionResult result() {
        return new CountingRuleRegistry().get(CONFIG.countingRule()).tally(VOTES, CONFIG);
    }

    SampleElection changePhase(ElectionPhase phase) {
        return add(EntryType.PHASE_CHANGE, "commission-panel", new PhaseChangePayload("demo-2026", phase));
    }

    SampleElection add(EntryType type, String sender, Object payload) {
        entries.add(sign(type, sender, payload, entries.isEmpty() ? null : records().getLast()));
        return this;
    }

    /** Entry with every signature, placed after the given one. */
    BulletinEntry sign(EntryType type, String sender, Object payload, EntryRecord last) {
        byte[] json = BulletinJson.write(payload);
        byte[] signature = new EcdsaSigner(keys.get(sender).getPrivate()).sign(PayloadEntry.senderBytes(type, json));
        return EntryFactory.forType(type, new EcdsaSigner(keys.get("bulletin-board").getPrivate()), Clock.systemUTC())
                .create(new String(json, StandardCharsets.UTF_8), sender,
                        Base64.getEncoder().encodeToString(signature), last);
    }

    List<EntryRecord> records() {
        return new ArrayList<>(entries.stream().map(entry -> ((PayloadEntry) entry).toRecord()).toList());
    }

    ElectionRecord record() {
        return ElectionRecord.of(records());
    }

    VotingToken newToken() throws GeneralSecurityException {
        byte[] value = new byte[VotingToken.VALUE_BYTES];
        RANDOM.nextBytes(value);
        Signature signer = Signature.getInstance("RSASSA-PSS");
        signer.setParameter(new PSSParameterSpec("SHA-384", "MGF1", MGF1ParameterSpec.SHA384, 48, 1));
        signer.initSign(tokenKey.getPrivate());
        signer.update(value);
        return new VotingToken(value, signer.sign());
    }

    static EncryptedBallot encrypt(BallotOption vote, VotingToken token) {
        List<String> options = CONFIG.options().stream().map(BallotOption::id).toList();
        return new BallotEncryptor("demo-2026", options, ELECTION_KEY).encrypt(vote.id(), token.value());
    }

    private static BigInteger randomExponent() {
        return new BigInteger(255, RANDOM);
    }
}
