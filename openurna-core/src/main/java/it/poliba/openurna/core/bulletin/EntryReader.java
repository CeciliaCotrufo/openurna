package it.poliba.openurna.core.bulletin;

import it.poliba.openurna.core.crypto.EcdsaSigner;
import it.poliba.openurna.core.crypto.Hashes;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.Base64;

/** Rebuilds stored entries and rejects any entry whose hash or signatures do not match. */
public final class EntryReader {

    private EntryReader() {
    }

    public static BulletinEntry read(EntryRecord record, PublicKey boardKey, SenderKeys senderKeys) {
        byte[] payload = record.payloadJson().getBytes(StandardCharsets.UTF_8);

        PublicKey senderKey = senderKeys.keyOf(record.sender());
        if (senderKey == null) {
            throw new IllegalStateException("Unknown sender at entry " + record.sequence());
        }
        if (!EcdsaSigner.verify(senderKey, PayloadEntry.senderBytes(record.type(), payload),
                Base64.getDecoder().decode(record.senderSignature()))) {
            throw new IllegalStateException("Invalid sender signature at entry " + record.sequence());
        }

        BulletinEntry entry = rebuild(record);
        if (!EcdsaSigner.verify(boardKey, entry.canonicalBytes(), Base64.getDecoder().decode(record.signature()))) {
            throw new IllegalStateException("Invalid board signature at entry " + record.sequence());
        }
        entry.seal(record.hash(), record.signature());
        return entry;
    }

    /**
     * Checks only the hash: it does not prove who wrote the entry. Only for the local tests
     * without certificates; everybody else uses {@link #read}.
     */
    public static BulletinEntry readWithoutSignatures(EntryRecord record) {
        BulletinEntry entry = rebuild(record);
        entry.seal(record.hash(), record.signature());
        return entry;
    }

    private static BulletinEntry rebuild(EntryRecord record) {
        BulletinEntry entry = PayloadEntry.of(record.type(), record.payloadJson().getBytes(StandardCharsets.UTF_8),
                record.sender(), record.senderSignature());
        entry.assignPosition(record.sequence(), record.previousHash(), record.timestamp());
        if (!Hashes.sha256Hex(entry.canonicalBytes()).equals(record.hash())) {
            throw new IllegalStateException("Hash mismatch at entry " + record.sequence());
        }
        return entry;
    }
}
