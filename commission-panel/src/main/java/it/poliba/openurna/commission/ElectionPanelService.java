package it.poliba.openurna.commission;

import it.poliba.openurna.commission.nodes.DkgStatus;
import it.poliba.openurna.commission.nodes.KeyGenerationService;
import it.poliba.openurna.commission.nodes.NodeStatus;
import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Consumer;

/**
 * Operations of the commission on the election. The State pattern decides if an
 * operation is allowed; only then the new phase is written on the bulletin board.
 */
@Service
public class ElectionPanelService {

    private final ElectionBoard board;
    private final KeyGenerationService keyGeneration;

    /** Configuration being prepared: it can change until it is published. */
    private Election draft = new Election();

    public ElectionPanelService(ElectionBoard board, KeyGenerationService keyGeneration) {
        this.board = board;
        this.keyGeneration = keyGeneration;
    }

    /** Returns the published election or, before the publication, the draft. */
    public synchronized Election current() {
        return board.current().orElse(draft);
    }

    public synchronized boolean isPublished() {
        return board.current().isPresent();
    }

    /** Saves the draft. After the publication the configuration cannot change (RF1). */
    public synchronized void configure(ElectionConfig config) {
        requireNotPublished();
        draft.configure(config);
    }

    /** Asks the scrutineer nodes to create the key of the election being prepared (RF2). */
    public synchronized void startKeyGeneration() {
        requireNotPublished();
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
        requireNotPublished();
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

    private void changePhase(Consumer<Election> transition) {
        Election election = board.current()
                .orElseThrow(() -> new IllegalStateException("The configuration is not published yet"));
        transition.accept(election);
        board.publishPhaseChange(election.config().electionId(), election.phase());
    }

    private ElectionConfig preparedConfig() {
        if (draft.config() == null) {
            throw new IllegalStateException("The election has no configuration yet");
        }
        return draft.config();
    }

    private void requireNotPublished() {
        if (isPublished()) {
            throw new IllegalStateException("The configuration is already published");
        }
    }
}
