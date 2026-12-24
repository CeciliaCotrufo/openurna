package it.poliba.openurna.core.bulletin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * An entry of the append-only bulletin board.
 * Every entry is linked to the previous one through its hash, so that any
 * modification or deletion breaks the chain (RNF2). Entries can only be created
 * by the factories in this package: the constructor is package-private, so no
 * entry can skip chaining and signing.
 */

public abstract class BulletinEntry {
        public static final String GENESIS_HASH = "0".repeat(64);

        private long sequence = -1;
        private String previousHash;
        private Instant timestamp;
        private String hash;
        private String signature;

        BulletinEntry() {
        }

        public abstract EntryType type();
        protected abstract byte[] payloadBytes();

        public final byte[] canonicalBytes(){
            if(sequence<0){
                throw new IllegalStateException("Entry has no position in the chain yet");
            }
            try(ByteArrayOutputStream buffer = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(buffer)){
                out.writeLong(sequence);
                writeString(out, previousHash);
                out.writeLong(timestamp.toEpochMilli());
                writeString(out, type().name());
                byte[] payload = payloadBytes();
                out.writeInt(payload.length);
                out.write(payload);
                out.flush();
                return buffer.toByteArray();
            } catch (IOException e){
                throw new UncheckedIOException(e);
            }
        }
        final void assignPosition(long sequence, String previousHash, Instant timestamp){
            if(this.sequence >= 0){
                throw new IllegalStateException("Position alredy assigned");
            }
            this.sequence = sequence;
            this.previousHash = previousHash;
            this.timestamp = timestamp;
        }
        final void seal(String hash, String signature){
            if(this.hash != null){
                throw new IllegalStateException("Entry alredy seald");
            }
            this.hash = hash;
            this.signature = signature;
        }

        protected static void writeString(DataOutputStream out, String value) throws IOException {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            out.writeInt(bytes.length);
            out.write(bytes);
        }

        public long sequence(){
            return sequence;
        }

        public String previousHash(){
            return previousHash;
        }

        public Instant timestamp(){
            return timestamp;
        }

        public String hash(){
            return hash;
        }

        public String signature(){
            return signature;
        }
}
