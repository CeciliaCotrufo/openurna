package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.BulletinEntry;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.core.JacksonException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Local copy of the bulletin board (RF6). The board sends every new entry (Observer pattern); in
 * addition, at regular intervals the copy is compared with the board and with the other nodes
 * (anti-entropy, RF8), which recovers the lost entries and finds a tampering within 5 minutes (RNF2).
 */
public class ReplicaService implements BoardCopy {

    private static final Logger LOG = LoggerFactory.getLogger(ReplicaService.class);

    private static final String BOARD = "bulletin-board";
    private static final String VOTES = "ballot-box";

    /** The whole board is read again in 4 checks, one each minute; a small board in one check. */
    private static final int PARTS = 4;
    private static final int MIN_PART = 200;

    private final ReplicaStore store;
    private final Consumer<EntryRecord> reader;
    private final BoardSource board;
    private final List<Peer> peers;

    private final List<EntryRecord> entries = new CopyOnWriteArrayList<>();
    private final Map<String, String> problems = new ConcurrentSkipListMap<>();
    private int nextToCompare;
    private int partsDone;
    private int sizeAtLastCount;
    private volatile Instant lastCheck;

    /** @param reader refuses with an exception an entry with a wrong hash or signature */
    ReplicaService(ReplicaStore store, Consumer<EntryRecord> reader, BoardSource board, List<Peer> peers) {
        this.store = store;
        this.reader = reader;
        this.board = board;
        this.peers = peers;
        for (EntryRecord entry : store.readAll()) {
            verifyNext(entry);
            entries.add(entry);
        }
    }

    /**
     * Receives an entry from the board. If some entries are missing before it, they are read
     * from the board.
     *
     * @throws ReplicaException if the entry does not agree with the copy
     */
    synchronized void receive(EntryRecord entry) {
        try {
            if (entry.sequence() > entries.size()) {
                readNewEntries();
            }
            add(entry);
        } catch (ReplicaException e) {
            startAgain();
            report(BOARD, e.getMessage());
            throw e;
        }
    }

    @Override
    @Scheduled(fixedDelayString = "${openurna.replica.interval}", initialDelayString = "5s")
    public void verify() {
        try {
            if (compareWithTheBoard()) {
                solved(BOARD);
            }
        } catch (ReplicaException e) {
            report(BOARD, e.getMessage());
        } catch (UnreachableException e) {
            LOG.warn("Comparison not done: {}", e.getMessage());
        }
        countTheVotes();
        peers.forEach(this::compareWith);
        lastCheck = Instant.now();
    }

    @Override
    public List<EntryRecord> entries() {
        return List.copyOf(entries);
    }

    Optional<EntryHash> hashAt(int sequence) {
        return sequence >= 0 && sequence < entries.size()
                ? Optional.of(new EntryHash(sequence, entries.get(sequence).hash())) : Optional.empty();
    }

    @Override
    public ReplicaStatus status() {
        List<EntryRecord> copy = entries();
        return new ReplicaStatus(copy.size(), copy.isEmpty() ? null : copy.getLast().hash(), lastCheck,
                Map.copyOf(problems));
    }

    @Override
    public boolean disagreesWithTheBoard() {
        return problems.containsKey(BOARD);
    }

    /**
     * Compares the next part of the board and reads the new entries. After a difference it starts
     * again from the first entry.
     *
     * @return true if all the parts, one after the other, are equal to the copy
     */
    private synchronized boolean compareWithTheBoard() {
        try {
            boolean wholeBoard = comparePart();
            readNewEntries();
            return wholeBoard;
        } catch (ReplicaException e) {
            startAgain();
            throw e;
        }
    }

    /**
     * The end of each part follows the board while it grows. In this way an entry is read again
     * after at most {@value #PARTS} checks, even if new votes keep arriving.
     */
    private boolean comparePart() {
        int size = entries.size();
        int endOfPart = (int) Math.ceilDiv((long) size * (partsDone + 1), PARTS);
        int end = Math.min(size, Math.max(endOfPart, nextToCompare + MIN_PART));
        while (nextToCompare < end) {
            List<EntryRecord> page = board.page(nextToCompare);
            if (page.isEmpty()) {
                throw new ReplicaException("la voce " + nextToCompare + " non c'è più");
            }
            for (EntryRecord published : page) {
                if (nextToCompare < size) {
                    if (!published.equals(entries.get(nextToCompare))) {
                        throw new ReplicaException("la voce " + nextToCompare + " è stata modificata");
                    }
                    nextToCompare++;
                }
            }
        }
        if (end < size) {
            partsDone++;
            return false;
        }
        startAgain();
        return true;
    }

    private void startAgain() {
        nextToCompare = 0;
        partsDone = 0;
    }

    /**
     * The votes cannot be more than the ballots issued by the identity server (RF8, RNF3). The
     * number of ballots arrives once a minute, so the votes are counted from the next check.
     */
    private synchronized void countTheVotes() {
        List<EntryRecord> copy = entries();
        int votes = 0;
        int issued = 0;
        try {
            for (EntryRecord entry : copy) {
                switch (entry.type()) {
                    case CONFIG -> {
                        votes = 0;
                        issued = 0;
                    }
                    case VOTE -> votes += entry.sequence() < sizeAtLastCount ? 1 : 0;
                    case ISSUED_COUNT -> issued = BulletinJson.read(
                            entry.payloadJson().getBytes(StandardCharsets.UTF_8), IssuedCountPayload.class).count();
                    default -> {
                        // The other entries do not change the count
                    }
                }
            }
        } catch (JacksonException e) {
            report(VOTES, "il numero delle schede rilasciate non è leggibile");
            return;
        }
        sizeAtLastCount = copy.size();
        if (votes > issued) {
            report(VOTES, votes + " voti, ma solo " + issued + " schede rilasciate");
        } else {
            solved(VOTES);
        }
    }

    private void readNewEntries() {
        List<EntryRecord> page = board.page(entries.size());
        while (!page.isEmpty()) {
            page.forEach(this::add);
            page = board.page(entries.size());
        }
    }

    /** An entry that is already in the copy must be the same one. */
    private void add(EntryRecord entry) {
        if (entry.sequence() >= 0 && entry.sequence() < entries.size()) {
            if (!entry.equals(entries.get((int) entry.sequence()))) {
                throw new ReplicaException("la voce " + entry.sequence() + " è stata modificata");
            }
            return;
        }
        verifyNext(entry);
        store.append(entry);
        entries.add(entry);
    }

    private void verifyNext(EntryRecord entry) {
        String previousHash = entries.isEmpty() ? BulletinEntry.GENESIS_HASH : entries.getLast().hash();
        if (entry.sequence() != entries.size() || !previousHash.equals(entry.previousHash())) {
            throw new ReplicaException("la catena si interrompe alla voce " + entries.size());
        }
        try {
            reader.accept(entry);
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ReplicaException("la voce " + entry.sequence() + " ha un'impronta o una firma sbagliata");
        }
    }

    /**
     * Compares only the last hash: the chain makes it depend on all the other entries. If the other
     * node is behind there is nothing to compare: it will do the same with its own last hash.
     */
    private void compareWith(Peer peer) {
        int last = entries.size() - 1;
        hashAt(last).ifPresent(own -> peer.hashAt(last).ifPresent(hash -> {
            if (own.hash().equals(hash)) {
                solved(peer.name());
            } else {
                report(peer.name(), "la sua copia è diversa alla voce " + last);
            }
        }));
    }

    private void report(String who, String problem) {
        if (!problem.equals(problems.put(who, problem))) {
            LOG.error("TAMPERING? {}: {}", who, problem);
        }
    }

    private void solved(String who) {
        if (problems.remove(who) != null) {
            LOG.info("{} agrees again with the local copy", who);
        }
    }
}
