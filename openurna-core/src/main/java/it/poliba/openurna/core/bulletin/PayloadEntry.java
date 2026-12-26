package it.poliba.openurna.core.bulletin;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Entry whose content is a JSON document stored byte for byte: the hash covers
 * exactly the bytes that were received, so no JSON re-serialization is needed.
 * The nested classes are the concrete products of the Factory Method pattern.
 */
public abstract class PayloadEntry extends BulletinEntry {

    private final byte[] payload;
    private final String sender;
    private final String senderSignature;

    PayloadEntry(byte[] payload, String sender, String senderSignature) {
        this.payload = payload.clone();
        this.sender = sender;
        this.senderSignature = senderSignature;
    }

    /** Sender, sender signature and content, so the board signature covers all three. */
    @Override
    protected byte[] payloadBytes() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeBlock(out, sender.getBytes(StandardCharsets.UTF_8));
        writeBlock(out, senderSignature.getBytes(StandardCharsets.UTF_8));
        writeBlock(out, payload);
        return out.toByteArray();
    }

    private static void writeBlock(ByteArrayOutputStream out, byte[] bytes) {
        out.writeBytes(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        out.writeBytes(bytes);
    }

    /** The bytes signed by the sender: entry type, newline, JSON content. */
    public static byte[] senderBytes(EntryType type, byte[] payload) {
        byte[] prefix = (type.name() + "\n").getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(prefix.length + payload.length).put(prefix).put(payload).array();
    }

    /** The JSON content, byte for byte. */
    public byte[] payload() {
        return payload.clone();
    }

    public String sender() {
        return sender;
    }

    public String senderSignature() {
        return senderSignature;
    }

    public EntryRecord toRecord() {
        return new EntryRecord(type(), sequence(), previousHash(), timestamp(), payloadJson(),
                sender, senderSignature, hash(), signature());
    }

    /** The JSON content of the entry. */
    public String payloadJson() {
        return new String(payload, StandardCharsets.UTF_8);
    }

    public static final class Config extends PayloadEntry {
        Config(byte[] payload, String sender, String signature) { super(payload, sender, signature); }
        @Override public EntryType type() { return EntryType.CONFIG; }
    }

    public static final class PhaseChange extends PayloadEntry {
        PhaseChange(byte[] payload, String sender, String signature) { super(payload, sender, signature); }
        @Override public EntryType type() { return EntryType.PHASE_CHANGE; }
    }

    public static final class Vote extends PayloadEntry {
        Vote(byte[] payload, String sender, String signature) { super(payload, sender, signature); }
        @Override public EntryType type() { return EntryType.VOTE; }
    }

    public static final class IssuedCount extends PayloadEntry {
        IssuedCount(byte[] payload, String sender, String signature) { super(payload, sender, signature); }
        @Override public EntryType type() { return EntryType.ISSUED_COUNT; }
    }

    public static final class Seal extends PayloadEntry {
        Seal(byte[] payload, String sender, String signature) { super(payload, sender, signature); }
        @Override public EntryType type() { return EntryType.SEAL; }
    }

    public static final class PartialDecryption extends PayloadEntry {
        PartialDecryption(byte[] payload, String sender, String signature) { super(payload, sender, signature); }
        @Override public EntryType type() { return EntryType.PARTIAL_DECRYPTION; }
    }

    public static final class Result extends PayloadEntry {
        Result(byte[] payload, String sender, String signature) { super(payload, sender, signature); }
        @Override public EntryType type() { return EntryType.RESULT; }
    }

    /** Creates the concrete product for a type. Package-private: used by factories and reader. */
    static PayloadEntry of(EntryType type, byte[] payload, String sender, String senderSignature) {
        return switch (type) {
            case CONFIG -> new Config(payload, sender, senderSignature);
            case PHASE_CHANGE -> new PhaseChange(payload, sender, senderSignature);
            case VOTE -> new Vote(payload, sender, senderSignature);
            case ISSUED_COUNT -> new IssuedCount(payload, sender, senderSignature);
            case SEAL -> new Seal(payload, sender, senderSignature);
            case PARTIAL_DECRYPTION -> new PartialDecryption(payload, sender, senderSignature);
            case RESULT -> new Result(payload, sender, senderSignature);
        };
    }
}