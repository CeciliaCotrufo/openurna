package it.poliba.openurna.core.crypto;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The example ballot was produced by the JavaScript client: Java must accept it unchanged. */
class BallotProofsTest {

    private static final String ELECTION = "demo-2026";
    private static final List<String> OPTIONS = List.of("lista-1", "lista-1:candidato-1", "lista-2", "BLANK");

    private static Map<String, List<String>> example;
    private static BigInteger publicKey;
    private static byte[] token;
    private static EncryptedBallot jsBallot;

    @BeforeAll
    static void readExample() throws Exception {
        example = new HashMap<>();
        try (InputStream in = BallotProofsTest.class.getResourceAsStream("/esempio-voto-cifrato.json")) {
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Matcher matcher = Pattern.compile("\"(\\w+)\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
            while (matcher.find()) {
                example.computeIfAbsent(matcher.group(1), key -> new ArrayList<>()).add(matcher.group(2));
            }
        }
        publicKey = number("publicKey", 0);
        token = Base64.getDecoder().decode(example.get("tokenValue").getFirst());
        List<EncryptedSelection> selections = new ArrayList<>();
        for (int i = 0; i < OPTIONS.size(); i++) {
            selections.add(new EncryptedSelection(example.get("optionId").get(i),
                    new ElGamalCiphertext(number("c1", i), number("c2", i)),
                    new BinaryProof(number("challenge0", i), number("challenge1", i),
                            number("response0", i), number("response1", i))));
        }
        jsBallot = new EncryptedBallot(ELECTION, selections,
                new SumProof(number("challenge", 0), number("response", 0)));
    }

    private static BigInteger number(String key, int index) {
        return new BigInteger(example.get(key).get(index), 16);
    }

    private static boolean isValid(EncryptedBallot ballot) {
        return BallotVerifier.isValid(ballot, ELECTION, token, OPTIONS, publicKey);
    }

    /** Copy of the ballot with one selection replaced. */
    private static EncryptedBallot withSelection(EncryptedBallot ballot, int index, EncryptedSelection selection) {
        List<EncryptedSelection> selections = new ArrayList<>(ballot.selections());
        selections.set(index, selection);
        return new EncryptedBallot(ballot.electionId(), selections, ballot.sumProof());
    }

    @Test
    void acceptsTheJavaScriptBallot() {
        assertTrue(isValid(jsBallot));
        assertEquals(example.get("receiptHash").getFirst(), jsBallot.receiptHash());
    }

    @Test
    void acceptsBallotsEncryptedInJava() {
        BallotEncryptor encryptor = new BallotEncryptor(ELECTION, OPTIONS, publicKey);
        for (String option : OPTIONS) {
            assertTrue(isValid(encryptor.encrypt(option, token)), option);
        }
    }

    @Test
    void rejectsAnotherToken() {
        assertFalse(BallotVerifier.isValid(jsBallot, ELECTION, new byte[32], OPTIONS, publicKey));
    }

    @Test
    void rejectsAnotherElection() {
        EncryptedBallot copied = new EncryptedBallot("other", jsBallot.selections(), jsBallot.sumProof());
        assertFalse(BallotVerifier.isValid(copied, "other", token, OPTIONS, publicKey));
    }

    @Test
    void rejectsMissingOptions() {
        EncryptedBallot shorter = new EncryptedBallot(ELECTION, jsBallot.selections().subList(0, 3),
                jsBallot.sumProof());
        assertFalse(isValid(shorter));
    }

    @Test
    void rejectsAChangedCiphertext() {
        EncryptedSelection first = jsBallot.selections().getFirst();
        ElGamalCiphertext oneMoreVote = new ElGamalCiphertext(first.ciphertext().c1(),
                first.ciphertext().c2().multiply(GroupParameters.G).mod(GroupParameters.P));
        assertFalse(isValid(withSelection(jsBallot, 0,
                new EncryptedSelection(first.optionId(), oneMoreVote, first.proof()))));
    }

    @Test
    void rejectsTwoChoices() {
        // Both selections have a valid 0/1 proof: only the sum proof can detect the second vote
        BallotEncryptor encryptor = new BallotEncryptor(ELECTION, OPTIONS, publicKey);
        EncryptedBallot first = encryptor.encrypt("lista-1", token);
        EncryptedBallot second = encryptor.encrypt("lista-2", token);
        assertFalse(isValid(withSelection(first, 2, second.selections().get(2))));
    }
}
