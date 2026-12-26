package it.poliba.openurna.core.crypto;

import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;

/**
 * Deterministic encoding rules shared by every component that hashes or signs data
 * (bulletin board, ballot box, verifier and the JavaScript client).
 * Integers are unsigned big-endian on a fixed number of bytes; strings and byte arrays
 * are prefixed with their length, so that field boundaries are unambiguous.
 */

public final class CanonicalEncoding {
    private CanonicalEncoding() {
    }

    public static byte[] fixed(BigInteger value, int length) {
        if(value.signum() < 0){
            throw new IllegalArgumentException("Negative values cannot be encoded");
        }
        byte[] raw = value.toByteArray();
        int start;
        if (raw.length > 1 && raw[0] == 0) {
            start = 1;
        }else {
            start = 0;
        }
        int size = raw.length - start;
        if(size > length){
            throw new IllegalArgumentException("Value does not fit in " + length + " bytes");
        }
        byte[] out = new byte[length];
        System.arraycopy(raw, start, out, length - size, size);
        return out;
    }

    public static void writeFixed(DataOutputStream out, BigInteger value, int length) throws IOException{
        out.write(fixed(value, length));
    }

    public static void writeString(DataOutputStream out, String value) throws IOException{
        writeBytes(out, value.getBytes(StandardCharsets.UTF_8));
    }

    public static void writeBytes(DataOutputStream out, byte[] value) throws IOException{
        out.writeInt(value.length);
        out.write(value);
    }

    public static byte[] concat(byte[]... parts){
        int length = 0;
        for(byte[] part : parts){
            length += part.length;
        }
        byte[] out = new byte[length];
        int offset = 0;
        for (byte[] part : parts){
            System.arraycopy(part, 0, out, offset, part.length);
            offset += part.length;
        }
        return out;
    }
}
