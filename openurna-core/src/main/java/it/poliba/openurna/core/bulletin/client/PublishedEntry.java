package it.poliba.openurna.core.bulletin.client;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * An entry in the JSON of the board, with all the fields needed to check the chain. The content
 * is in Base64, so whoever reads it gets exactly the bytes that were hashed and signed.
 */
public record PublishedEntry(EntryType type, long sequence, String previousHash, Instant timestamp, byte[] payload,
                             String sender, String senderSignature, String hash, String signature) {

    public PublishedEntry {
        Stream.of(type, previousHash, timestamp, payload, sender, senderSignature, hash, signature)
                .forEach(Objects::requireNonNull);
    }

    public static PublishedEntry of(EntryRecord entry) {
        return new PublishedEntry(entry.type(), entry.sequence(), entry.previousHash(), entry.timestamp(),
                entry.payloadJson().getBytes(StandardCharsets.UTF_8), entry.sender(), entry.senderSignature(),
                entry.hash(), entry.signature());
    }

    public EntryRecord toRecord() {
        return new EntryRecord(type, sequence, previousHash, timestamp, new String(payload, StandardCharsets.UTF_8),
                sender, senderSignature, hash, signature);
    }
}
