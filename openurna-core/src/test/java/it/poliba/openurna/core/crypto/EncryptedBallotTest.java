package it.poliba.openurna.core.crypto;

import org.junit.jupiter.api.Test;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import static it.poliba.openurna.core.crypto.GroupParameters.*;
import it.poliba.openurna.core.election.BallotOption;
import static org.junit.jupiter.api.Assertions.*;

class EncryptedBallotTest {

    private static final BigInteger ONE = BigInteger.ONE;

    private static EncryptedSelection selection(String optionId, BigInteger c2) {
        return new EncryptedSelection(optionId, new ElGamalCiphertext(G, c2), new BinaryProof(ONE, ONE, ONE, ONE));
    }

    private static EncryptedBallot ballot(BigInteger c2) {
        return new EncryptedBallot("election-1", List.of(selection("LIST_A", c2), selection(BallotOption.BLANK_ID, G)), new SumProof(ONE, ONE));
    }

    @Test
    void emptyBallotIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new EncryptedBallot("election-1", List.of(), new SumProof(ONE, ONE)));
    }

    @Test
    void duplicateOptionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new EncryptedBallot("election-1", List.of(selection("LIST_A", G), selection("LIST_A", G)), new SumProof(ONE, ONE)));
    }

    @Test
    void ciphertextOutOfRangeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ElGamalCiphertext(P, G));
        assertThrows(IllegalArgumentException.class, () -> new ElGamalCiphertext(BigInteger.ZERO, G));
    }

    @Test
    void proofValueOutOfRangeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new SumProof(Q, ONE));
        assertThrows(IllegalArgumentException.class, () -> new BinaryProof(ONE, ONE, ONE, Q));
    }

    @Test
    void subgroupMembershipIsChecked() {
        assertTrue(new ElGamalCiphertext(G, G).isInSubgroup());
        assertFalse(isInSubgroup(P.subtract(ONE)));
    }

    @Test
    void canonicalBytesAreDeterministic() {
        assertArrayEquals(ballot(G).canonicalBytes(), ballot(G).canonicalBytes());
        assertEquals(ballot(G).receiptHash(), ballot(G).receiptHash());
    }

    @Test
    void changingOneCiphertextChangesTheReceipt() {
        assertNotEquals(ballot(G).receiptHash(), ballot(G.multiply(G).mod(P)).receiptHash());
    }

    @Test
    void canonicalLengthMatchesTheFormat() {
        int selection = ElGamalCiphertext.BYTES + BinaryProof.BYTES;
        int expected = (4 + "election-1".length()) + 4 + (4 + "LIST_A".length() + selection) + (4 + "BLANK".length() + selection) + SumProof.BYTES;
        assertEquals(expected, ballot(G).canonicalBytes().length);
    }

    @Test
    void selectionsCannotBeChangedAfterCreation() {
        List<EncryptedSelection> list = new ArrayList<>(List.of(selection("LIST_A", G)));
        EncryptedBallot ballot = new EncryptedBallot("election-1", list, new SumProof(ONE, ONE));
        list.add(selection("LIST_B", G));
        assertEquals(1, ballot.selections().size());
        assertThrows(UnsupportedOperationException.class, () -> ballot.selections().add(selection("LIST_C", G)));
    }
}