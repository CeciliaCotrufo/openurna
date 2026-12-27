package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.client.PublishedEntry;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/** File of the local copy, in the volume of the node: one entry in JSON on each line, only added at the end. */
class ReplicaStore {

    private final Path file;

    ReplicaStore(Path file) {
        this.file = file;
    }

    /** Reads the whole copy. If the node stopped while writing the last line, that line is removed. */
    List<EntryRecord> readAll() {
        try {
            if (Files.notExists(file)) {
                return List.of();
            }
            byte[] content = Files.readAllBytes(file);
            int end = content.length;
            while (end > 0 && content[end - 1] != '\n') {
                end--;
            }
            if (end < content.length) {
                try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
                    channel.truncate(end);
                }
            }
            return new String(content, 0, end, StandardCharsets.UTF_8).lines()
                    .map(line -> BulletinJson.read(line.getBytes(StandardCharsets.UTF_8), PublishedEntry.class))
                    .map(PublishedEntry::toRecord)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Returns when the entry is really on the disk. */
    void append(EntryRecord entry) {
        try {
            Files.createDirectories(file.getParent());
            String line = new String(BulletinJson.write(PublishedEntry.of(entry)), StandardCharsets.UTF_8) + "\n";
            Files.writeString(file, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND, StandardOpenOption.DSYNC);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
