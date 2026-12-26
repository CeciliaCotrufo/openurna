package it.poliba.openurna.core.bulletin;

import it.poliba.openurna.core.crypto.Hashes;
import it.poliba.openurna.core.crypto.Signer;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;

/**
 * Creator of the Factory Method pattern. {@link #create} always performs the same steps:
 * sequence number, link to the previous hash, SHA-256 hash and signature. Subclasses only
 * decide which concrete entry to build, so no entry can skip chaining or signing (RNF2).
 */
public abstract class EntryFactory {

    private final Signer signer;
    private final Clock clock;

    protected EntryFactory(Signer signer, Clock clock) {
        this.signer = signer;
        this.clock = clock;
    }

    /** Builds the next entry after {@code last} (null for the first entry of the board). */
    public final BulletinEntry create(String payloadJson, String sender, String senderSignature, BulletinEntry last) {
        BulletinEntry entry = newEntry(payloadJson.getBytes(StandardCharsets.UTF_8), sender, senderSignature);
        long sequence;
        String previousHash;
        if (last == null) {
            sequence = 0;
            previousHash = BulletinEntry.GENESIS_HASH;
        } else {
            sequence = last.sequence() + 1;
            previousHash = last.hash();
        }
        entry.assignPosition(sequence, previousHash, Instant.now(clock).truncatedTo(ChronoUnit.MILLIS));
        byte[] canonical = entry.canonicalBytes();
        entry.seal(Hashes.sha256Hex(canonical), Base64.getEncoder().encodeToString(signer.sign(canonical)));
        return entry;
    }

    /** Factory method: the concrete entry for this factory's type. */
    protected abstract BulletinEntry newEntry(byte[] payload, String sender, String senderSignature);

    /** Returns the concrete factory for a type. */
    public static EntryFactory forType(EntryType type, Signer signer, Clock clock) {
        return new EntryFactory(signer, clock) {
            @Override
            protected BulletinEntry newEntry(byte[] payload, String sender, String senderSignature) {
                return PayloadEntry.of(type, payload, sender, senderSignature);
            }
        };
    }
}