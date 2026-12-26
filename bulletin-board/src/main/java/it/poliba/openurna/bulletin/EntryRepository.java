package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.crypto.Hashes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/** Data access layer of the bulletin board: it can only read and add entries (RNF2). */
@Repository
public class EntryRepository {

    /** Any fixed number works: it only identifies the lock of the bulletin board. */
    private static final long BOARD_LOCK = 1;

    private final JdbcClient jdbc;

    public EntryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Waits until no other transaction is adding an entry; released at the end of the transaction. */
    public void lockBoard() {
        jdbc.sql("SELECT pg_advisory_xact_lock(:lock)")
                .param("lock", BOARD_LOCK)
                .query((row, number) -> BOARD_LOCK)
                .single();
    }

    public Optional<EntryRecord> last() {
        return jdbc.sql("SELECT * FROM entry ORDER BY sequence DESC LIMIT 1")
                .query(EntryRepository::toRecord)
                .optional();
    }

    public Optional<EntryRecord> latest(EntryType type) {
        return jdbc.sql("SELECT * FROM entry WHERE type = :type ORDER BY sequence DESC LIMIT 1")
                .param("type", type.name())
                .query(EntryRepository::toRecord)
                .optional();
    }

    /** Entries in order, starting from a sequence number. */
    public List<EntryRecord> page(long from, int limit) {
        return jdbc.sql("SELECT * FROM entry WHERE sequence >= :from ORDER BY sequence LIMIT :limit")
                .param("from", from)
                .param("limit", limit)
                .query(EntryRepository::toRecord)
                .list();
    }

    /** The entry already created by the same request, if any. */
    public Optional<EntryRecord> withSameContent(EntryType type, String payloadJson) {
        return jdbc.sql("SELECT * FROM entry WHERE type = :type AND payload_hash = :payloadHash")
                .param("type", type.name())
                .param("payloadHash", payloadHash(payloadJson))
                .query(EntryRepository::toRecord)
                .optional();
    }

    public Optional<EntryRecord> voteWithToken(String tokenId) {
        return jdbc.sql("SELECT * FROM entry WHERE token_id = :tokenId")
                .param("tokenId", tokenId)
                .query(EntryRepository::toRecord)
                .optional();
    }

    public int countVotes(String electionId) {
        return jdbc.sql("SELECT count(*) FROM entry WHERE type = 'VOTE' AND election_id = :electionId")
                .param("electionId", electionId)
                .query(Integer.class)
                .single();
    }

    /** All the receipts: the browser looks for its own, so the board does not know which one matters. */
    public List<String> receiptHashes() {
        return jdbc.sql("SELECT receipt_hash FROM entry WHERE type = 'VOTE' ORDER BY sequence")
                .query(String.class)
                .list();
    }

    /**
     * @param tokenId     token of a vote, null for the other types
     * @param receiptHash receipt of a vote, null for the other types
     */
    public void insert(EntryRecord entry, String electionId, String tokenId, String receiptHash) {
        jdbc.sql("""
                        INSERT INTO entry (sequence, type, election_id, previous_hash, created_at, payload,
                                           payload_hash, sender, sender_signature, hash, signature,
                                           token_id, receipt_hash)
                        VALUES (:sequence, :type, :electionId, :previousHash, :createdAt, :payload,
                                :payloadHash, :sender, :senderSignature, :hash, :signature,
                                :tokenId, :receiptHash)
                        """)
                .param("sequence", entry.sequence())
                .param("type", entry.type().name())
                .param("electionId", electionId)
                .param("previousHash", entry.previousHash())
                .param("createdAt", entry.timestamp().atOffset(ZoneOffset.UTC))
                .param("payload", entry.payloadJson().getBytes(StandardCharsets.UTF_8))
                .param("payloadHash", payloadHash(entry.payloadJson()))
                .param("sender", entry.sender())
                .param("senderSignature", entry.senderSignature())
                .param("hash", entry.hash())
                .param("signature", entry.signature())
                .param("tokenId", tokenId, Types.VARCHAR)
                .param("receiptHash", receiptHash, Types.VARCHAR)
                .update();
    }

    private static String payloadHash(String payloadJson) {
        return Hashes.sha256Hex(payloadJson.getBytes(StandardCharsets.UTF_8));
    }

    private static EntryRecord toRecord(ResultSet row, int number) throws SQLException {
        return new EntryRecord(
                EntryType.valueOf(row.getString("type")),
                row.getLong("sequence"),
                row.getString("previous_hash"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                new String(row.getBytes("payload"), StandardCharsets.UTF_8),
                row.getString("sender"),
                row.getString("sender_signature"),
                row.getString("hash"),
                row.getString("signature"));
    }
}