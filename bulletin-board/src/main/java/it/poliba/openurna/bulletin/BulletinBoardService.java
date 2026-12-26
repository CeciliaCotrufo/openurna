package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryFactory;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.PayloadEntry;
import it.poliba.openurna.core.crypto.Signer;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

/** Logic layer of the bulletin board: adds signed and chained entries, and reads them. */
@Service
public class BulletinBoardService {

    static final int MAX_PAGE = 100;

    private final EntryRepository repository;
    private final EntryRules rules;
    private final TransactionTemplate transactions;
    private final Signer signer;
    private final Clock clock;

    public BulletinBoardService(EntryRepository repository, EntryRules rules, TransactionTemplate transactions,
                                Signer signer, Clock clock) {
        this.repository = repository;
        this.rules = rules;
        this.transactions = transactions;
        this.signer = signer;
        this.clock = clock;
    }

    /**
     * Adds an entry. If the same request arrives again, returns the entry already created:
     * a component can safely repeat a request when it did not receive the answer.
     *
     * @param sender          component that wrote the content, already authenticated
     * @param senderSignature its signature, already verified
     * @throws InvalidEntryException  if the content does not have the agreed format
     * @throws EntryConflictException if the board cannot accept the entry now
     */
    public EntryRecord append(EntryType type, byte[] json, String sender, String senderSignature) {
        String payloadJson = decode(json);
        EntryContent content = EntryContent.read(type, json);
        try {
            return transactions.execute(status -> {
                repository.lockBoard();
                Optional<EntryRecord> existing = existingEntry(type, payloadJson, content);
                if (existing.isPresent()) {
                    return existing.get();
                }
                rules.check(type, content);
                PayloadEntry entry = (PayloadEntry) EntryFactory.forType(type, signer, clock)
                        .create(payloadJson, sender, senderSignature, repository.last().orElse(null));
                repository.insert(entry.toRecord(), content.electionId(), content.tokenId(), content.receiptHash());
                return entry.toRecord();
            });
        } catch (DuplicateKeyException e) {
            throw new EntryConflictException("The board already contains this entry");
        }
    }

    public Optional<EntryRecord> head() {
        return repository.last();
    }

    public Optional<EntryRecord> latest(EntryType type) {
        return repository.latest(type);
    }

    public List<EntryRecord> page(long from, int limit) {
        return repository.page(from, Math.clamp(limit, 1, MAX_PAGE));
    }

    public List<String> receiptHashes() {
        return repository.receiptHashes();
    }

    /** For votes the token matters: the same token with another vote is refused. */
    private Optional<EntryRecord> existingEntry(EntryType type, String payloadJson, EntryContent content) {
        if (type != EntryType.VOTE) {
            return repository.withSameContent(type, payloadJson);
        }
        Optional<EntryRecord> vote = repository.voteWithToken(content.tokenId());
        vote.ifPresent(entry -> {
            byte[] published = entry.payloadJson().getBytes(StandardCharsets.UTF_8);
            if (!EntryContent.read(type, published).receiptHash().equals(content.receiptHash())) {
                throw new EntryConflictException("This token was already used for another vote");
            }
        });
        return vote;
    }

    /** Refuses invalid UTF-8: the text would not give back the same bytes that were signed. */
    private static String decode(byte[] json) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(json)).toString();
        } catch (CharacterCodingException e) {
            throw new InvalidEntryException("The content is not valid UTF-8", e);
        }
    }
}