package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyShareStoreTest {

    private static final KeyShare SHARE = new KeyShare(new DkgPublicPayload("../demo", 2, 1,
            BigInteger.TWO, BigInteger.TEN, List.of(BigInteger.ONE, BigInteger.TWO)), new BigInteger("123456789"));

    @TempDir
    Path folder;

    @Test
    void theShareIsReadAgainAfterARestart() {
        new KeyShareStore(folder, "password").save(SHARE);
        KeyShareStore restarted = new KeyShareStore(folder, "password");
        assertTrue(restarted.contains("../demo"));
        assertEquals(SHARE, restarted.load("../demo"));

        restarted.delete("../demo");
        assertFalse(restarted.contains("../demo"));
    }

    @Test
    void theFileIsEncrypted() throws IOException {
        new KeyShareStore(folder, "password").save(SHARE);
        try (Stream<Path> files = Files.list(folder)) {
            byte[] content = Files.readAllBytes(files.findFirst().orElseThrow());
            assertFalse(new String(content, StandardCharsets.ISO_8859_1).contains("secretShare"));
        }
        assertThrows(IllegalStateException.class, () -> new KeyShareStore(folder, "wrong").load("../demo"));
    }

    @Test
    void theShareIsNotPrintedInTheLogs() {
        assertFalse(SHARE.toString().contains("123456789"));
    }
}