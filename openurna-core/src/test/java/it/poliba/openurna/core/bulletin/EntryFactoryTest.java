package it.poliba.openurna.core.bulletin;

import it.poliba.openurna.core.crypto.EcdsaSigner;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;

import static org.junit.jupiter.api.Assertions.*;

class EntryFactoryTest {

    private static KeyPair keys;

    @BeforeAll
    static void generateKeys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        keys = generator.generateKeyPair();
    }

    private static EntryFactory factory(EntryType type) {
        return EntryFactory.forType(type, new EcdsaSigner(keys.getPrivate()), Clock.systemUTC());
    }

    private static BulletinEntry reread(BulletinEntry e) {
        return EntryReader.read(e.type(), e.sequence(), e.previousHash(), e.timestamp(),
                ((PayloadEntry) e).payloadJson(), e.hash(), e.signature(), keys.getPublic());
    }

    @Test
    void entriesAreChained() {
        BulletinEntry first = factory(EntryType.CONFIG).create("{\"electionId\":\"e1\"}", null);
        BulletinEntry second = factory(EntryType.PHASE_CHANGE).create("{\"phase\":\"OPEN\"}", first);
        assertEquals(0, first.sequence());
        assertEquals(BulletinEntry.GENESIS_HASH, first.previousHash());
        assertEquals(1, second.sequence());
        assertEquals(first.hash(), second.previousHash());
        assertEquals(EntryType.PHASE_CHANGE, second.type());
    }

    @Test
    void readerAcceptsAnUnchangedEntry() {
        BulletinEntry entry = factory(EntryType.VOTE).create("{\"ballot\":{}}", null);
        assertEquals(entry.hash(), reread(entry).hash());
    }

    @Test
    void readerRejectsAChangedPayload() {
        BulletinEntry e = factory(EntryType.VOTE).create("{\"ballot\":{}}", null);
        assertThrows(IllegalStateException.class, () -> EntryReader.read(e.type(), e.sequence(),
                e.previousHash(), e.timestamp(), "{\"ballot\":{\"x\":1}}", e.hash(), e.signature(), keys.getPublic()));
    }

    @Test
    void readerRejectsAWrongSignature() throws Exception {
        BulletinEntry e = factory(EntryType.SEAL).create("{\"voteCount\":3}", null);
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair other = generator.generateKeyPair();
        assertThrows(IllegalStateException.class, () -> EntryReader.read(e.type(), e.sequence(),
                e.previousHash(), e.timestamp(), ((PayloadEntry) e).payloadJson(), e.hash(), e.signature(),
                other.getPublic()));
    }
}