package it.poliba.openurna.core.crypto;

import org.junit.jupiter.api.Test;
import java.math.BigInteger;
import static org.junit.jupiter.api.Assertions.*;

class CanonicalEncodingTest {
    @Test
    void zeroIsAllZeroBytes(){
        assertArrayEquals(new byte[4], CanonicalEncoding.fixed(BigInteger.ZERO, 4));
    }

    @Test
    void valueIsPaddedOnTheLeft(){
        assertArrayEquals(new byte[] {0, 0, 1, 2}, CanonicalEncoding.fixed(BigInteger.valueOf(0x0102), 4));
    }

    @Test
    void signByteIsRemoved(){
        assertArrayEquals(new byte[] {0, (byte) 0xFF}, CanonicalEncoding.fixed(BigInteger.valueOf(255), 2));
    }

    @Test
    void tooLargeValueIsRejected(){
        assertThrows(IllegalArgumentException.class, () -> CanonicalEncoding.fixed(BigInteger.valueOf(256), 1));
    }

    @Test
    void negativeValueIsRejected(){
        assertThrows(IllegalArgumentException.class, () -> CanonicalEncoding.fixed(BigInteger.ONE.negate(),4));
    }
}