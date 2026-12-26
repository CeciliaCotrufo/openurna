package it.poliba.openurna.core.bulletin;

import java.nio.charset.StandardCharsets;

/**
 * Entry whose content is a JSON document stored byte for byte: the hash covers
 * exactly the bytes that were received, so no JSON re-serialization is needed.
 * The nested classes are the concrete products of the Factory Method pattern.
 */
public abstract class PayloadEntry extends BulletinEntry {

    private final byte[] payload;

    PayloadEntry(byte[] payload) {
        this.payload = payload.clone();
    }

    @Override
    protected byte[] payloadBytes() {
        return payload.clone();
    }

    /** The JSON content of the entry. */
    public String payloadJson() {
        return new String(payload, StandardCharsets.UTF_8);
    }

    public static final class Config extends PayloadEntry {
        Config(byte[] payload) { super(payload); }
        @Override public EntryType type() { return EntryType.CONFIG; }
    }

    public static final class PhaseChange extends PayloadEntry {
        PhaseChange(byte[] payload) { super(payload); }
        @Override public EntryType type() { return EntryType.PHASE_CHANGE; }
    }

    public static final class Vote extends PayloadEntry {
        Vote(byte[] payload) { super(payload); }
        @Override public EntryType type() { return EntryType.VOTE; }
    }

    public static final class IssuedCount extends PayloadEntry {
        IssuedCount(byte[] payload) { super(payload); }
        @Override public EntryType type() { return EntryType.ISSUED_COUNT; }
    }

    public static final class Seal extends PayloadEntry {
        Seal(byte[] payload) { super(payload); }
        @Override public EntryType type() { return EntryType.SEAL; }
    }

    public static final class PartialDecryption extends PayloadEntry {
        PartialDecryption(byte[] payload) { super(payload); }
        @Override public EntryType type() { return EntryType.PARTIAL_DECRYPTION; }
    }

    public static final class Result extends PayloadEntry {
        Result(byte[] payload) { super(payload); }
        @Override public EntryType type() { return EntryType.RESULT; }
    }

    /** Creates the concrete product for a type. Package-private: used by factories and reader. */
    static PayloadEntry of(EntryType type, byte[] payload) {
        return switch (type) {
            case CONFIG -> new Config(payload);
            case PHASE_CHANGE -> new PhaseChange(payload);
            case VOTE -> new Vote(payload);
            case ISSUED_COUNT -> new IssuedCount(payload);
            case SEAL -> new Seal(payload);
            case PARTIAL_DECRYPTION -> new PartialDecryption(payload);
            case RESULT -> new Result(payload);
        };
    }
}