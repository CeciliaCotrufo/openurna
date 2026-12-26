package it.poliba.openurna.core.bulletin;

import it.poliba.openurna.core.crypto.EcdsaSigner;
import it.poliba.openurna.core.crypto.Hashes;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Base64;

/** Rebuilds stored entries and rejects any entry whose hash or signature does not match. */
public final class EntryReader {

    private EntryReader() {
    }

    public static BulletinEntry read(EntryType type, long sequence, String previousHash, Instant timestamp, String payloadJson, String hash, String signature, PublicKey boardKey) {
        BulletinEntry entry = PayloadEntry.of(type, payloadJson.getBytes(StandardCharsets.UTF_8));
        entry.assignPosition(sequence, previousHash, timestamp);
        byte[] canonical = entry.canonicalBytes();
        if (!Hashes.sha256Hex(canonical).equals(hash)) {
            throw new IllegalStateException("Hash mismatch at entry " + sequence);
        }
        if (!EcdsaSigner.verify(boardKey, canonical, Base64.getDecoder().decode(signature))) {
            throw new IllegalStateException("Invalid signature at entry " + sequence);
        }
        entry.seal(hash, signature);
        return entry;
    }
}