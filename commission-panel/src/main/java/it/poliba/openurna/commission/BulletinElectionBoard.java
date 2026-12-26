package it.poliba.openurna.commission;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ResultPayload;
import it.poliba.openurna.core.election.Election;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.tally.ElectionResult;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Writes the entries of the commission on the bulletin board: CONFIG, PHASE_CHANGE
 * and RESULT.
 */
@Component
public class BulletinElectionBoard implements ElectionBoard {

    private final BulletinBoard board;
    private final TokenKeyClient tokenKeys;
    private final BallotBoxKeys ballotBoxes;

    public BulletinElectionBoard(BulletinBoard board, TokenKeyClient tokenKeys, BallotBoxKeys ballotBoxes) {
        this.board = board;
        this.tokenKeys = tokenKeys;
        this.ballotBoxes = ballotBoxes;
    }

    @Override
    public Optional<Election> current() {
        return board.currentElection()
                .map(published -> Election.restore(published.config().election(), published.phase()));
    }

    @Override
    public void publishConfig(ElectionConfig config, ElectionKeys keys) {
        board.publish(EntryType.CONFIG,
                ConfigPayload.complete(config, tokenKeys.tokenKey(config.electionId()), keys, ballotBoxes.read()));
    }

    @Override
    public void publishPhaseChange(String electionId, ElectionPhase phase) {
        board.publish(EntryType.PHASE_CHANGE, new PhaseChangePayload(electionId, phase));
    }

    @Override
    public void publishResult(String electionId, ElectionResult result) {
        board.publish(EntryType.RESULT, new ResultPayload(electionId, result));
    }

    @Override
    public Optional<ElectionResult> result(String electionId) {
        return board.latest(EntryType.RESULT)
                .map(entry -> entry.read(ResultPayload.class))
                .filter(payload -> payload.electionId().equals(electionId))
                .map(ResultPayload::result);
    }
}
