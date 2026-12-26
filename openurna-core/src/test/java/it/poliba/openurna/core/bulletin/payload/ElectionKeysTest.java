package it.poliba.openurna.core.bulletin.payload;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectionKeysTest {

    private static BigInteger power(int exponent) {
        return G.modPow(BigInteger.valueOf(exponent), P);
    }

    /** Node with the polynomial a + b*x. */
    private static ScrutineerKey node(int index, int verificationExponent, int a, int b) {
        return new ScrutineerKey(index, power(verificationExponent), List.of(power(a), power(b)), null);
    }

    /** The sum of the polynomials is 65 + 25x: 90, 115 and 140 at the three indexes. */
    private static final List<ScrutineerKey> NODES = List.of(node(1, 90, 11, 5), node(2, 115, 23, 7), node(3, 140, 31, 13));

    @Test
    void keysOfTheSamePolynomialsAreConsistent() {
        assertTrue(new ElectionKeys(power(65), 2, NODES).areConsistent());
    }

    @Test
    void wrongKeysAreFound() {
        assertFalse(new ElectionKeys(power(66), 2, NODES).areConsistent());
        assertFalse(new ElectionKeys(power(65), 2, List.of(NODES.get(0), node(2, 116, 23, 7), NODES.get(2))).areConsistent());
        assertFalse(new ElectionKeys(power(65), 1, NODES).areConsistent());
        assertFalse(new ElectionKeys(power(65), 2, List.of(NODES.get(1), NODES.get(0), NODES.get(2))).areConsistent());
    }

    @Test
    void valuesOutsideTheGroupAreFound() {
        ScrutineerKey outside = new ScrutineerKey(1, P.subtract(power(90)), NODES.getFirst().commitments(), null);

        assertFalse(new ElectionKeys(power(65), 2, List.of(outside, NODES.get(1), NODES.get(2))).areConsistent());
    }

    @Test
    void thresholdCannotBeMoreThanTheScrutineers() {
        assertThrows(IllegalArgumentException.class, () -> new ElectionKeys(power(65), 4, NODES));
    }
}
