package it.poliba.openurna.core.crypto;

import org.junit.jupiter.api.Test;
import java.math.BigInteger;
import static it.poliba.openurna.core.crypto.GroupParameters.*;
import static org.junit.jupiter.api.Assertions.*;

class GroupParametersTest {

    @Test
    void qIsA256BitPrime() {
        assertEquals(256, Q.bitLength());
        assertTrue(Q.isProbablePrime(100));
    }

    @Test
    void pIsA4096BitPrime() {
        assertEquals(4096, P.bitLength());
        assertTrue(P.isProbablePrime(100));
    }

    @Test
    void qDividesPMinusOne() {
        assertEquals(BigInteger.ZERO, P.subtract(BigInteger.ONE).mod(Q));
    }

    @Test
    void qDoesNotDivideCofactor() {
        assertNotEquals(BigInteger.ZERO, R.mod(Q));
    }

    @Test
    void gGeneratesTheSubgroupOfOrderQ() {
        assertTrue(G.compareTo(BigInteger.ONE) > 0 && G.compareTo(P) < 0);
        assertEquals(BigInteger.ONE, G.modPow(Q, P));
    }

    @Test
    void fixedLengthsMatchTheGroup() {
        assertEquals(ELEMENT_BYTES, (P.bitLength() + 7) / 8);
        assertEquals(EXPONENT_BYTES, (Q.bitLength() + 7) / 8);
    }
}