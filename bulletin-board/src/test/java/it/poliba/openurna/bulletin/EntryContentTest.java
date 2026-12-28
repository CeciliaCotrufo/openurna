package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BinaryProof;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.crypto.SumProof;
import it.poliba.openurna.core.crypto.VotingToken;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntryContentTest {

    private static final BigInteger ONE = BigInteger.ONE;

    private static String vote() {
        EncryptedSelection selection = new EncryptedSelection("BLANK",
                new ElGamalCiphertext(ONE, GroupParameters.G), new BinaryProof(ONE, ONE, ONE, ONE));
        return new String(BulletinJson.write(new VotePayload(
                new EncryptedBallot("demo-2026", List.of(selection), new SumProof(ONE, ONE)),
                new VotingToken(new byte[VotingToken.VALUE_BYTES], new byte[VotingToken.SIGNATURE_BYTES]))),
                StandardCharsets.UTF_8);
    }

    private static EntryContent read(String json) {
        return EntryContent.read(EntryType.VOTE, json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theUnknownFieldsAreRefusedAtEveryLevel() {
        String vote = vote();
        assertEquals("demo-2026", read(vote).electionId());
        for (String object : List.of("{", "\"token\":{", "\"ballot\":{", "\"ciphertext\":{")) {
            assertTrue(vote.contains(object), object);
            int start = vote.indexOf(object) + object.length();
            String changed = vote.substring(0, start) + "\"student\":\"m.rossi\"," + vote.substring(start);
            assertThrows(InvalidEntryException.class, () -> read(changed), object);
        }
    }
}
