package it.poliba.openurna.core.crypto;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class VotingTokenTest {

    private static byte[] filled(int length, int value){
        byte[] bytes = new byte[length];
        Arrays.fill(bytes, (byte) value);
        return bytes;
    }

    private static VotingToken sample(){
        return new VotingToken(filled(VotingToken.VALUE_BYTES, 1), filled(VotingToken.SIGNATURE_BYTES, 2));
    }

    @Test
    void wrongLengthAreRejected(){
        assertThrows(IllegalArgumentException.class, () -> new VotingToken(filled(31, 1), filled(VotingToken.SIGNATURE_BYTES, 2)));
        assertThrows(IllegalArgumentException.class, () -> new VotingToken(filled(VotingToken.VALUE_BYTES, 1), filled(383, 2)));
    }

    @Test
    void tokenCannotBeChangedFromOutside(){
        byte[] value = filled(VotingToken.VALUE_BYTES, 1);
        VotingToken token = new VotingToken(value, filled(VotingToken.SIGNATURE_BYTES, 2));
        value[0] = 9;
        token.value()[1] = 9;
        assertEquals(1, token.value()[0]);
        assertEquals(1, token.value()[1]);
    }

    @Test
    void tokenWithSameContentAreEqual(){
        assertEquals(sample(), sample());
        assertEquals(sample().hashCode(), sample().hashCode());
    }

    @Test
    void canonicalBytesAreValueThenSignature(){
        byte[] bytes = sample().canonicalBytes();
        assertEquals(VotingToken.VALUE_BYTES + VotingToken.SIGNATURE_BYTES, bytes.length);
        assertEquals(1, bytes[0]);
        assertEquals(2, bytes[VotingToken.VALUE_BYTES]);
    }

    @Test
    void base64RoundTrip(){
        VotingToken token = sample();
        assertEquals(token, VotingToken.fromBase64(token.valueBase64(), token.signatureBase64()));
    }
}
