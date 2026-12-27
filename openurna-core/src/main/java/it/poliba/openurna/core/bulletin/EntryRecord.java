package it.poliba.openurna.core.bulletin;

import java.time.Instant;

/** All stored fields of an entry, as saved in the database and published by the API. */
public record EntryRecord(EntryType type, long sequence, String previousHash, Instant timestamp,
                          String payloadJson, String sender, String senderSignature,
                          String hash, String signature) {
}