package it.poliba.openurna.core.crypto;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 hashing used for the bulletin board hash chain.
 */

public final class Hashes {
    private Hashes() {
    }

    /**
     * Returns the SHA-256 digest of the given bytes as a lowercase hex string.
     */

    public static String sha256Hex(byte[] data){
        try{
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException e){
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
