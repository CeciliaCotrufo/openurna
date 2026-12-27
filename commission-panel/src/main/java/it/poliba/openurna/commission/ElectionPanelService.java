package it.poliba.openurna.commission;

import it.poliba.openurna.commission.nodes.DkgStatus;
import it.poliba.openurna.commission.nodes.KeyGenerationService;
import it.poliba.openurna.commission.nodes.NodeStatus;
import it.poliba.openurna.commission.tally.TallyService;
import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.tally.ElectionResult;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Operations of the commission on the election. The State pattern decides if an
 * operation is allowed; only then the new phase is written on the bulletin board.
 */
@Service
public class ElectionPanelService {

    private final ElectionBoard board;
    private final KeyGenerationService keyGeneration;
    private final TallyService tally;

    /** Configuration being prepared: it can change until it is published. */
    private Election draft = new Election();

    public ElectionPanelService(ElectionBoard board, KeyGenerationService keyGeneration, TallyService tally) {
        this.board = board;
        this.keyGeneration = keyGeneration;
        this.tally = tally;
    }

    /**
     * Returns the election on the board or, if it is over or there is none, the one being
     * prepared.
     */
    public synchronized Election current() {
        return board.current().filter(published -> !isReplacedByDraft(published)).orElse(draft);
    }

    /** True if {@link #current()} is on the board, false if it is still a draft. */
    public synchronized boolean isPublished() {
        return board.current().filter(published -> !isReplacedByDraft(published)).isPresent();
    }

    /** True if the commission can prepare an election: one at a time is on the board. */
    public synchronized boolean canConfigure() {
        return board.current().map(ElectionPanelService::isOver).orElse(true);
    }

    /** Configuration being prepared, if there is one. */
    public synchronized Optional<ElectionConfig> draftConfig() {
        return Optional.ofNullable(draft.config());
    }

    private static boolean isOver(Election published) {
        return published.phase() == ElectionPhase.PUBLISHED;
    }

    /** A draft with the same id was already published, but the answer of the board was lost. */
    private boolean isReplacedByDraft(Election published) {
        return isOver(published) && draftConfig()
                .filter(config -> !config.electionId().equals(published.config().electionId()))
                .isPresent();
    }

    /**
     * Saves the draft. After the publication the configuration cannot change (RF1).
     *
     * @throws IllegalArgumentException if the id belongs to the last election
     */
    public synchronized void configure(ElectionConfig config) {
        requireNoElectionInProgress();
        if (board.current().filter(last -> last.config().electionId().equals(config.electionId())).isPresent()) {
            throw new IllegalArgumentException("l'identificativo " + config.electionId() + " è già stato usato");
        }
        draft.configure(config);
    }

    /** Asks the scrutineer nodes to create the key of the election being prepared (RF2). */
    public synchronized void startKeyGeneration() {
        requireNoElectionInProgress();
        keyGeneration.start(preparedConfig().electionId());
    }

    /** Status of the scrutineer nodes for the election being prepared. */
    public List<NodeStatus<DkgStatus>> keyGenerationStatus(String electionId) {
        return keyGeneration.status(electionId);
    }

    /**
     * Writes the configuration on the board, where nobody can modify it. Without the keys of
     * all the nodes nothing is written.
     */
    public synchronized void publishConfig() {
        requireNoElectionInProgress();
        ElectionConfig config = preparedConfig();
        board.publishConfig(config, keyGeneration.keys(config.electionId()));
        draft = new Election();
    }

    public synchronized void open() {
        changePhase(Election::open);
    }

    public synchronized void close() {
        changePhase(Election::close);
    }

    /** Starts the tally if enough scrutineers see the same sealed board (RF11). */
    public synchronized void startTally() {
        changePhase(election -> election.startTally(tally.confirmations(election.config().electionId())));
    }

    /**
     * Counts the votes and publishes the result (RF12). If something fails the phase does not
     * change and the operation can be repeated.
     */
    public synchronized void publishResults() {
        changePhase(election -> {
            election.publishResults();
            String electionId = election.config().electionId();
            // Already there if the last attempt stopped before the change of phase
            if (board.result(electionId).isEmpty()) {
                board.publishResult(electionId, tally.count(electionId));
            }
        });
    }

    private void changePhase(Consumer<Election> transition) {
        Election election = board.current()
                .orElseThrow(() -> new IllegalStateException("The configuration is not published yet"));
        transition.accept(election);
        board.publishPhaseChange(election.config().electionId(), election.phase());
    }

    public Optional<ElectionResult> result(String electionId) {
        return board.result(electionId);
    }

    private ElectionConfig preparedConfig() {
        if (draft.config() == null) {
            throw new IllegalStateException("The election has no configuration yet");
        }
        return draft.config();
    }

    private void requireNoElectionInProgress() {
        if (!canConfigure()) {
            throw new IllegalStateException("The configuration is already published");
        }
    }
}
