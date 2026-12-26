package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.crypto.BinaryProof;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.crypto.SumProof;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.ElectionResult;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BulletinJsonTest {

    private static final BigInteger ONE = BigInteger.ONE;
    private static final ElectionConfig CONFIG = new ElectionConfig("demo-2026", "Consiglio DEI", List.of("DEI"),
            List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
            Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
    private static final VotePayload VOTE = new VotePayload(
            new EncryptedBallot("demo-2026", List.of(new EncryptedSelection("BLANK",
                    new ElGamalCiphertext(ONE, GroupParameters.G), new BinaryProof(ONE, ONE, ONE, ONE))),
                    new SumProof(ONE, BigInteger.TWO)),
            new VotingToken(new byte[VotingToken.VALUE_BYTES], new byte[VotingToken.SIGNATURE_BYTES]));

    @Test
    void voteCanBeReadBack() {
        assertEquals(VOTE, BulletinJson.read(BulletinJson.write(VOTE), VotePayload.class));
    }

    @Test
    void integersAreHexadecimalWithAFixedLength() {
        String json = new String(BulletinJson.write(VOTE), StandardCharsets.UTF_8);

        assertTrue(json.contains("\"c1\":\"" + "0".repeat(1023) + "1\""));
        assertTrue(json.contains("\"sumProof\":{\"challenge\":\"" + "0".repeat(63) + "1\","
                + "\"response\":\"" + "0".repeat(63) + "2\"}"));
    }

    @Test
    void otherFormatsAreRefused() {
        assertRefused("\"challenge\":\"" + "0".repeat(63) + "1\"", "\"challenge\":\"1\"");
        assertRefused("\"challenge\":\"" + "0".repeat(63) + "1\"", "\"challenge\":1");
        assertRefused("\"c1\":\"0", "\"c1\":\"-");
        assertRefused("\"c1\":\"0", "\"other\":\"0");
        assertRefused("\"sumProof\"", "\"other\"");
    }

    private static void assertRefused(String original, String replacement) {
        String json = new String(BulletinJson.write(VOTE), StandardCharsets.UTF_8);
        assertTrue(json.contains(original));
        byte[] changed = json.replace(original, replacement).getBytes(StandardCharsets.UTF_8);
        assertThrows(JacksonException.class, () -> BulletinJson.read(changed, VotePayload.class));
    }

    private static String json(Object payload) {
        return new String(BulletinJson.write(payload), StandardCharsets.UTF_8);
    }

    @Test
    void electionKeyIsWrittenOnlyWhenItExists() {
        ConfigPayload withoutKey = new ConfigPayload(CONFIG, new byte[] {1, 2, 3}, null);
        assertTrue(json(withoutKey).endsWith("\"tokenKey\":\"AQID\"}"));
        assertNull(BulletinJson.read(BulletinJson.write(withoutKey), ConfigPayload.class).electionKey());

        ConfigPayload withKey = new ConfigPayload(CONFIG, new byte[] {1, 2, 3}, GroupParameters.G);
        assertTrue(json(withKey).matches(".*\"electionKey\":\"[0-9a-f]{1024}\"}"));
        ConfigPayload read = BulletinJson.read(BulletinJson.write(withKey), ConfigPayload.class);
        assertEquals(CONFIG, read.election());
        assertEquals(GroupParameters.G, read.electionKey());

        assertThrows(IllegalArgumentException.class,
                () -> new ConfigPayload(CONFIG, new byte[0], GroupParameters.P.subtract(ONE)));
    }

    @Test
    void completeConfigContainsTheScrutineers() {
        ScrutineerKey scrutineer = new ScrutineerKey(1, GroupParameters.G, List.of(GroupParameters.G), "PEM");
        ConfigPayload config = ConfigPayload.complete(CONFIG, new byte[] {1, 2, 3},
                new ElectionKeys(GroupParameters.G, 1, List.of(scrutineer)),
                List.of(new BallotBoxKey("ballot-box-1", new byte[] {4, 5, 6})));

        assertTrue(json(config).matches(".*\"threshold\":1,\"scrutineers\":\\[\\{\"index\":1,"
                + "\"verificationKey\":\"[0-9a-f]{1024}\",\"commitments\":\\[\"[0-9a-f]{1024}\"],"
                + "\"certificate\":\"PEM\"}],"
                + "\"ballotBoxes\":\\[\\{\"name\":\"ballot-box-1\",\"signingKey\":\"BAUG\"}]}"), json(config));
        assertEquals(List.of(scrutineer),
                BulletinJson.read(BulletinJson.write(config), ConfigPayload.class).scrutineers());
    }

    @Test
    void otherContentsHaveTheAgreedFormat() {
        assertEquals("{\"electionId\":\"demo-2026\",\"phase\":\"OPEN\"}",
                json(new PhaseChangePayload("demo-2026", ElectionPhase.OPEN)));
        assertEquals("{\"electionId\":\"demo-2026\",\"count\":7,\"finalCount\":true}",
                json(new IssuedCountPayload("demo-2026", 7, true)));
        assertEquals("{\"electionId\":\"demo-2026\",\"voteCount\":7}", json(new SealPayload("demo-2026", 7)));
    }

    @Test
    void resultCanBeReadBack() {
        ResultPayload result = new ResultPayload("demo-2026", new ElectionResult(
                Map.of("lista-1", 5), Map.of(), 2, Map.of("lista-1", 1), List.of()));

        assertEquals(result, BulletinJson.read(BulletinJson.write(result), ResultPayload.class));
    }
}
