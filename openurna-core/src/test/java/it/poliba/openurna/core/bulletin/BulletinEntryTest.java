package it.poliba.openurna.core.bulletin;

import it.poliba.openurna.core.crypto.Hashes;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class BulletinEntryTest {
    private static final class TestEntry extends BulletinEntry{
        private final String content;

        TestEntry(String content){
            this.content = content;
        }

        @Override
        public EntryType type(){
            return EntryType.CONFIG;
        }

        @Override
        protected byte[] payloadBytes(){
            return content.getBytes(StandardCharsets.UTF_8);
        }
    }

    private static TestEntry positioned(String content){
        TestEntry entry = new TestEntry(content);
        entry.assignPosition(0, BulletinEntry.GENESIS_HASH, Instant.ofEpochMilli(1_000));
        return entry;
    }

    @Test
    void sameContentProducesSameHash(){
        String first = Hashes.sha256Hex(positioned("election").canonicalBytes());
        String second = Hashes.sha256Hex(positioned("election").canonicalBytes());
        assertEquals(first, second);
    }

    @Test
    void differentContentProducesDifferentHash(){
        String original = Hashes.sha256Hex(positioned("election").canonicalBytes());
        String tampered = Hashes.sha256Hex(positioned("e1ection").canonicalBytes());
        assertNotEquals(original, tampered);
    }

    @Test
    void positionCannotBeAssignedTwice(){
        TestEntry entry = positioned("election");
        assertThrows(IllegalStateException.class, () -> entry.assignPosition(1, BulletinEntry.GENESIS_HASH, Instant.now()));
    }

    @Test
    void entryCannotBeSealdTwice(){
        TestEntry entry = positioned("election");
        entry.seal("hash", "signature");
        assertThrows(IllegalStateException.class, () -> entry.seal("other", "other"));
    }

    @Test
    void canonicalBytesRequiredPosition(){
        assertThrows(IllegalStateException.class, () -> new TestEntry("election").canonicalBytes());
    }
}
