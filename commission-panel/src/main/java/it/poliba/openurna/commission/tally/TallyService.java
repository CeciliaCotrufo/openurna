package it.poliba.openurna.commission.tally;

import it.poliba.openurna.commission.nodes.DecryptionStatus;
import it.poliba.openurna.commission.nodes.NodeStatus;
import it.poliba.openurna.commission.nodes.SealStatus;
import it.poliba.openurna.commission.nodes.TallyNodes;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BoardEntry;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.election.SealConfirmations;
import it.poliba.openurna.core.tally.ElectionResult;
import it.poliba.openurna.core.tally.HomomorphicTally;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Tally of the election (RF11), done only with what is written on the bulletin board: the
 * panel never sees a decrypted ballot or a share of the private key (RNF1).
 */
@Service
public class TallyService {

    private final BulletinBoard board;
    private final TallyNodes nodes;
    private final DecryptionProofCheck proofs;

    public TallyService(BulletinBoard board, TallyNodes nodes, DecryptionProofCheck proofs) {
        this.board = board;
        this.nodes = nodes;
        this.proofs = proofs;
    }

    /** Final hash seen by each node; empty if the ballot box has not sealed the board yet. */
    public Optional<List<NodeStatus<SealStatus>>> sealStatus(String electionId) {
        return seal(electionId).map(seal -> nodes.sealStatus(electionId, seal));
    }

    /** Input of the State pattern, which decides if the tally can start. */
    public SealConfirmations confirmations(String electionId) {
        return confirmations(electionId, sealStatus(electionId)
                .orElseThrow(() -> new TallyException("L'urna non ha ancora sigillato la bacheca.")));
    }

    public SealConfirmations confirmations(String electionId, List<NodeStatus<SealStatus>> status) {
        return new SealConfirmations(threshold(config(electionId)),
                count(status, SealStatus.CONFIRMED), count(status, SealStatus.DIFFERENT));
    }

    private static int count(List<NodeStatus<SealStatus>> nodes, SealStatus status) {
        return (int) nodes.stream().filter(node -> node.status() == status).count();
    }

    /**
     * Who published the partial decryption. The board is the only one that counts: a node
     * that was switched off after the publication is not missing.
     */
    public List<NodeStatus<DecryptionStatus>> decryptionStatus(String electionId) {
        Map<Integer, PartialDecryptionPayload> published = partials(config(electionId), requireSeal(electionId));
        return nodes.decryptionStatus(electionId).stream()
                .map(node -> published.containsKey(node.index())
                        ? new NodeStatus<>(node.index(), DecryptionStatus.PUBLISHED) : node)
                .toList();
    }

    /** True if there are as many partial decryptions as the threshold. */
    public boolean canCount(String electionId) {
        ConfigPayload config = config(electionId);
        return partials(config, requireSeal(electionId)).size() >= threshold(config);
    }

    /**
     * Counts the votes. The result does not depend on which scrutineers answered, so it can
     * be repeated safely.
     *
     * @throws TallyException if the partial decryptions are wrong or not enough
     */
    public ElectionResult count(String electionId) {
        ConfigPayload config = config(electionId);
        BoardEntry seal = requireSeal(electionId);
        List<EncryptedBallot> ballots = ballots(electionId, seal);
        Map<String, ElGamalCiphertext> totals = HomomorphicTally.encryptedTotals(config.election(), ballots);

        List<PartialDecryptionPayload> valid = partials(config, seal).values().stream()
                .filter(partial -> proofs.isValid(
                        partial, config.scrutineers().get(partial.scrutineerIndex() - 1).verificationKey(), totals))
                .toList();
        if (valid.size() < threshold(config)) {
            throw new TallyException("Servono le decifrature valide di almeno " + threshold(config) + " scrutatori.");
        }
        try {
            return HomomorphicTally.count(config.election(), ballots, valid);
        } catch (IllegalArgumentException e) {
            throw new TallyException("I totali non si possono decifrare: una decifratura parziale è sbagliata.", e);
        }
    }

    /** Ballots of the election, which must be as many as the ballot box declared. */
    private List<EncryptedBallot> ballots(String electionId, BoardEntry seal) {
        long start = board.latest(EntryType.CONFIG).orElseThrow().sequence();
        List<EncryptedBallot> ballots = new ArrayList<>();
        for (BoardEntry entry : board.entriesFrom(start)) {
            if (entry.type() == EntryType.VOTE && entry.sequence() < seal.sequence()) {
                EncryptedBallot ballot = entry.read(VotePayload.class).ballot();
                if (ballot.electionId().equals(electionId)) {
                    ballots.add(ballot);
                }
            }
        }
        int declared = seal.read(SealPayload.class).voteCount();
        if (ballots.size() != declared) {
            throw new TallyException("Sulla bacheca ci sono " + ballots.size() + " voti, ma l'urna ne ha dichiarati "
                    + declared + ".");
        }
        return ballots;
    }

    /**
     * Partial decryptions written after the seal, by scrutineer. Only those of this same board
     * count, and only if the scrutineer wrote its own; the first one is kept.
     */
    private Map<Integer, PartialDecryptionPayload> partials(ConfigPayload config, BoardEntry seal) {
        Map<Integer, PartialDecryptionPayload> partials = new TreeMap<>();
        for (BoardEntry entry : board.entriesFrom(seal.sequence() + 1)) {
            if (entry.type() == EntryType.PARTIAL_DECRYPTION) {
                PartialDecryptionPayload partial = entry.read(PartialDecryptionPayload.class);
                if (partial.electionId().equals(config.election().electionId())
                        && seal.hash().equals(partial.sealHash())
                        && isScrutineer(partial.scrutineerIndex(), entry.sender(), config.scrutineers())) {
                    partials.putIfAbsent(partial.scrutineerIndex(), partial);
                }
            }
        }
        return partials;
    }

    private static boolean isScrutineer(int index, String sender, List<ScrutineerKey> scrutineers) {
        return index >= 1 && index <= scrutineers.size() && ("scrutineer-" + index).equals(sender);
    }

    private Optional<BoardEntry> seal(String electionId) {
        return board.latest(EntryType.SEAL)
                .filter(seal -> seal.read(SealPayload.class).electionId().equals(electionId));
    }

    private BoardEntry requireSeal(String electionId) {
        return seal(electionId).orElseThrow(() -> new TallyException("Manca il sigillo della bacheca."));
    }

    private ConfigPayload config(String electionId) {
        ConfigPayload config = board.currentElection()
                .filter(published -> published.electionId().equals(electionId))
                .orElseThrow(() -> new TallyException("Manca la configurazione dell'elezione."))
                .config();
        if (config.threshold() == null || config.scrutineers() == null) {
            throw new TallyException("Nella configurazione mancano i dati degli scrutatori.");
        }
        return config;
    }

    private static int threshold(ConfigPayload config) {
        return config.threshold();
    }
}
