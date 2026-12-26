package it.poliba.openurna.core.bulletin;

import it.poliba.openurna.core.crypto.EcdsaSigner;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class EntryFactoryTest {

    private static final String SENDER = "ballot-box";

    private static KeyPair board;
    private static KeyPair sender;
    private static SenderKeys senders;

    @BeforeAll
    static void generateKeys() throws Exception {
        board = newKeyPair();
        sender = newKeyPair();
        senders = name -> SENDER.equals(name) ? sender.getPublic() : null;
    }

    private static KeyPair newKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    /** Creates an entry of one type with a sender signature made for another (or the same) type. */
    private static PayloadEntry create(EntryType type, EntryType signedType, String json, EntryRecord last) {
        byte[] senderSignature = new EcdsaSigner(sender.getPrivate())
                .sign(PayloadEntry.senderBytes(signedType, json.getBytes(StandardCharsets.UTF_8)));
        return (PayloadEntry) EntryFactory.forType(type, new EcdsaSigner(board.getPrivate()), Clock.systemUTC())
                .create(json, SENDER, Base64.getEncoder().encodeToString(senderSignature), last);
    }

    private static PayloadEntry create(EntryType type, String json, EntryRecord last) {
        return create(type, type, json, last);
    }

    @Test
    void entriesAreChained() {
        PayloadEntry first = create(EntryType.CONFIG, "{\"electionId\":\"e1\"}", null);
        BulletinEntry second = create(EntryType.PHASE_CHANGE, "{\"phase\":\"OPEN\"}", first.toRecord());
        assertEquals(0, first.sequence());
        assertEquals(BulletinEntry.GENESIS_HASH, first.previousHash());
        assertEquals(1, second.sequence());
        assertEquals(first.hash(), second.previousHash());
        assertEquals(EntryType.PHASE_CHANGE, second.type());
    }

    @Test
    void readerAcceptsAnUnchangedEntry() {
        PayloadEntry entry = create(EntryType.VOTE, "{\"ballot\":{}}", null);
        assertEquals(entry.hash(), EntryReader.read(entry.toRecord(), board.getPublic(), senders).hash());
    }

    @Test
    void readerRejectsAChangedPayload() {
        EntryRecord r = create(EntryType.VOTE, "{\"ballot\":{}}", null).toRecord();
        EntryRecord changed = new EntryRecord(r.type(), r.sequence(), r.previousHash(), r.timestamp(),
                "{\"ballot\":{\"x\":1}}", r.sender(), r.senderSignature(), r.hash(), r.signature());
        assertThrows(IllegalStateException.class, () -> EntryReader.read(changed, board.getPublic(), senders));
    }

    @Test
    void onlyTheHashIsCheckedWithoutSignatures() {
        EntryRecord r = create(EntryType.VOTE, "{\"ballot\":{}}", null).toRecord();
        EntryRecord changed = new EntryRecord(r.type(), r.sequence(), r.previousHash(), r.timestamp(),
                "{\"ballot\":{\"x\":1}}", r.sender(), r.senderSignature(), r.hash(), r.signature());

        assertEquals(r.hash(), EntryReader.readWithoutSignatures(r).hash());
        assertThrows(IllegalStateException.class, () -> EntryReader.readWithoutSignatures(changed));
    }

    @Test
    void readerRejectsAWrongBoardSignature() throws Exception {
        EntryRecord record = create(EntryType.SEAL, "{\"voteCount\":3}", null).toRecord();
        KeyPair other = newKeyPair();
        assertThrows(IllegalStateException.class, () -> EntryReader.read(record, other.getPublic(), senders));
    }

    @Test
    void readerRejectsAnUnknownSender() {
        EntryRecord record = create(EntryType.VOTE, "{\"ballot\":{}}", null).toRecord();
        assertThrows(IllegalStateException.class,
                () -> EntryReader.read(record, board.getPublic(), name -> null));
    }

    @Test
    void readerRejectsASignatureMadeForAnotherType() {
        EntryRecord record = create(EntryType.RESULT, EntryType.SEAL, "{\"voteCount\":3}", null).toRecord();
        assertThrows(IllegalStateException.class, () -> EntryReader.read(record, board.getPublic(), senders));
    }
}