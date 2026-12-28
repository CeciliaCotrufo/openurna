package it.poliba.openurna.scrutineer.decryption;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.bulletin.payload.SealHashPayload;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BallotVerifier;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.PartialDecryptor;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.tally.HomomorphicTally;
import it.poliba.openurna.scrutineer.dkg.KeyShare;
import it.poliba.openurna.scrutineer.replica.BoardCopy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Partial decryption of the totals, done by this node after its scrutineer confirms (RF11). The
 * node trusts only its own copy of the board and its own key: it checks everything again before
 * using its share, and it never decrypts a single vote (RNF1).
 */
public class DecryptionService {

    private static final Logger LOG = LoggerFactory.getLogger(DecryptionService.class);

    private final int index;
    private final BoardCopy copy;
    private final Function<String, Optional<KeyShare>> keys;
    private final BulletinBoard board;
    private final BiPredicate<VotingToken, ConfigPayload> tokenCheck;

    private volatile boolean working;
    private volatile String problem;
    private String electionWithCheckedKeys;

    /**
     * @param keys       share of the key of an election, if this node has it
     * @param tokenCheck checks the signature of a voting token with the key written in CONFIG
     */
    DecryptionService(int index, BoardCopy copy, Function<String, Optional<KeyShare>> keys, BulletinBoard board,
                      BiPredicate<VotingToken, ConfigPayload> tokenCheck) {
        this.index = index;
        this.copy = copy;
        this.keys = keys;
        this.board = board;
        this.tokenCheck = tokenCheck;
    }

    /** Position and hash of SEAL in the local copy; empty if it has not arrived yet. */
    Optional<SealHashPayload> seal(String electionId) {
        return ElectionCopy.of(electionId, copy.entries())
                .flatMap(ElectionCopy::seal)
                .map(seal -> new SealHashPayload(electionId, index, seal.sequence(), seal.hash()));
    }

    DecryptionStatus status(String electionId) {
        return ElectionCopy.of(electionId, copy.entries()).map(this::statusOf).orElse(DecryptionStatus.NOT_READY);
    }

    NodeOverview overview() {
        Optional<ElectionCopy> election = ElectionCopy.last(copy.entries());
        return new NodeOverview(index,
                election.map(ElectionCopy::electionId).orElse(null),
                election.map(last -> last.config().election().title()).orElse(null),
                election.map(ElectionCopy::phase).orElse(null),
                election.flatMap(ElectionCopy::seal).map(EntryRecord::hash).orElse(null),
                election.map(this::statusOf).orElse(DecryptionStatus.NOT_READY),
                working, problem, copy.status());
    }

    /**
     * Compares the keys in CONFIG with the ones created by the nodes as soon as they are published:
     * with other keys the votes would not be secret, so the scrutineer must know it before the tally.
     */
    @Scheduled(fixedDelayString = "${openurna.replica.interval}", initialDelayString = "10s")
    public synchronized void checkPublishedKeys() {
        ElectionCopy election = ElectionCopy.last(copy.entries()).orElse(null);
        if (election == null || election.electionId().equals(electionWithCheckedKeys)) {
            return;
        }
        electionWithCheckedKeys = election.electionId();
        try {
            requireOwnKey(election);
            problem = null;
        } catch (DecryptionException e) {
            problem = e.getMessage();
            LOG.error("Wrong keys in CONFIG: {}", e.getMessage());
        }
    }

    /**
     * Starts the decryption and does not wait for its end: with many votes the checks are long.
     *
     * @throws DecryptionException if there is nothing to confirm now
     */
    synchronized void confirm(String electionId) {
        if (working) {
            return;
        }
        if (status(electionId) != DecryptionStatus.WAITING_CONFIRMATION) {
            throw new DecryptionException("Adesso non c'è nessuno scrutinio da confermare.");
        }
        working = true;
        problem = null;
        Thread.ofVirtual().name("decryption").start(() -> decryptAndPublish(electionId));
    }

    private void decryptAndPublish(String electionId) {
        try {
            PartialDecryptionPayload decryption = decrypt(electionId);
            publish(decryption);
            LOG.info("Partial decryption published");
        } catch (DecryptionException e) {
            problem = e.getMessage();
            LOG.error("Partial decryption refused: {}", e.getMessage());
        } catch (RuntimeException e) {
            problem = "Errore imprevisto: la decifratura non è stata pubblicata. Riprova.";
            LOG.error("Partial decryption failed", e);
        } finally {
            working = false;
        }
    }

    private PartialDecryptionPayload decrypt(String electionId) {
        copy.verify();
        if (copy.disagreesWithTheBoard()) {
            throw new DecryptionException("La bacheca è diversa dalla copia di questo nodo: non decifro.");
        }
        ElectionCopy election = ElectionCopy.of(electionId, copy.entries()).orElseThrow();
        KeyShare key = requireOwnKey(election);
        EntryRecord seal = election.seal().orElseThrow();
        List<VotePayload> votes = election.votes();
        requireValidVotes(election, votes, ElectionCopy.read(seal, SealPayload.class).voteCount());
        Map<String, ElGamalCiphertext> totals = HomomorphicTally.encryptedTotals(election.config().election(),
                votes.stream().map(VotePayload::ballot).toList());
        return PartialDecryptor.decrypt(electionId, index, seal.hash(), key.secretShare(), totals);
    }

    /** The keys in CONFIG must be the ones created by the nodes: the panel could have changed them (RF2). */
    private KeyShare requireOwnKey(ElectionCopy election) {
        KeyShare key = keys.apply(election.electionId())
                .orElseThrow(() -> new DecryptionException("Questo nodo non ha la chiave dell'elezione."));
        DkgPublicPayload own = key.publicData();
        ConfigPayload config = election.config();
        List<ScrutineerKey> scrutineers = config.scrutineers();
        boolean same = scrutineers != null && index <= scrutineers.size()
                && own.electionKey().equals(config.electionKey())
                && config.threshold() != null && config.threshold() == own.threshold()
                && own.verificationKey().equals(scrutineers.get(index - 1).verificationKey())
                && own.commitments().equals(scrutineers.get(index - 1).commitments())
                && new ElectionKeys(config.electionKey(), config.threshold(), scrutineers).areConsistent();
        if (!same) {
            throw new DecryptionException(
                    "Le chiavi pubblicate non sono quelle create dagli scrutatori: non decifro.");
        }
        return key;
    }

    /** Each vote has its own valid token and exactly one choice; they are as many as the ballot box declared. */
    private void requireValidVotes(ElectionCopy election, List<VotePayload> votes, int declared) {
        if (votes.size() != declared) {
            throw new DecryptionException("I voti sono " + votes.size() + ", ma l'urna ne ha dichiarati "
                    + declared + ": non decifro.");
        }
        long tokens = votes.stream().map(vote -> vote.token().id()).distinct().count();
        ConfigPayload config = election.config();
        List<String> options = config.election().options().stream().map(BallotOption::id).toList();
        boolean valid = tokens == votes.size() && votes.parallelStream().allMatch(vote ->
                tokenCheck.test(vote.token(), config)
                        && BallotVerifier.isValid(vote.ballot(), election.electionId(), vote.token().value(),
                                options, config.electionKey()));
        if (!valid) {
            throw new DecryptionException("Sulla bacheca c'è un voto non valido o ripetuto: non decifro.");
        }
    }

    /** If the answer of the board was lost the first time, the entry is already there. */
    private void publish(PartialDecryptionPayload decryption) {
        BulletinBoardException error = null;
        try {
            board.publish(EntryType.PARTIAL_DECRYPTION, decryption);
        } catch (BulletinBoardException e) {
            error = e;
        }
        copy.verify();
        if (error != null && status(decryption.electionId()) != DecryptionStatus.PUBLISHED) {
            LOG.warn(error.getMessage());
            throw new DecryptionException(error.isRefused() ? "La bacheca ha rifiutato la decifratura."
                    : "La bacheca non risponde: riprova tra poco.");
        }
    }

    private DecryptionStatus statusOf(ElectionCopy election) {
        if (election.hasDecryptionOf("scrutineer-" + index)) {
            return DecryptionStatus.PUBLISHED;
        }
        return election.phase() == ElectionPhase.TALLYING && election.seal().isPresent()
                ? DecryptionStatus.WAITING_CONFIRMATION : DecryptionStatus.NOT_READY;
    }
}
