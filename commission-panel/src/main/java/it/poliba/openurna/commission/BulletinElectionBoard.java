package it.poliba.openurna.commission;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Writes the entries of the commission on the bulletin board: CONFIG and PHASE_CHANGE.
 */
@Component
public class BulletinElectionBoard implements ElectionBoard {

    private final BulletinBoard board;
    private final TokenKeyClient tokenKeys;

    public BulletinElectionBoard(BulletinBoard board, TokenKeyClient tokenKeys) {
        this.board = board;
        this.tokenKeys = tokenKeys;
    }

    @Override
    public Optional<Election> current() {
        return board.currentElection()
                .map(published -> Election.restore(published.config().election(), published.phase()));
    }

    /** The election key is still missing: it needs the distributed key generation. */
    @Override
    public void publishConfig(ElectionConfig config) {
        board.publish(EntryType.CONFIG, new ConfigPayload(config, tokenKeys.tokenKey(config.electionId()), null));
    }

    @Override
    public void publishPhaseChange(String electionId, ElectionPhase phase) {
        board.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload(electionId, phase));
    }
}
