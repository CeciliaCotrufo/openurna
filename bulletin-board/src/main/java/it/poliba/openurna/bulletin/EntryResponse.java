package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;

import java.nio.charset.StandardCharsets;

/**
 * Entry as published by the REST API. The payload is in Base64: whoever reads it gets
 * exactly the bytes that were hashed and signed.
 */
record EntryResponse(String type, long sequence, String previousHash, String timestamp, byte[] payload,
                     String sender, String senderSignature, String hash, String signature) {

    static EntryResponse of(EntryRecord entry) {
        return new EntryResponse(entry.type().name(), entry.sequence(), entry.previousHash(),
                entry.timestamp().toString(), entry.payloadJson().getBytes(StandardCharsets.UTF_8),
                entry.sender(), entry.senderSignature(), entry.hash(), entry.signature());
    }
}