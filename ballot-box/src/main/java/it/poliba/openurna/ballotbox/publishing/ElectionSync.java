package it.poliba.openurna.ballotbox.publishing;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.ballotbox.storage.StoredElection;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.election.ElectionPhase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Copies the election and its phase from the bulletin board into ballot-db (RF1, RF10).
 * If the board is down the vote goes on with the last known phase.
 */
@Service
public class ElectionSync {

    private static final Logger LOG = LoggerFactory.getLogger(ElectionSync.class);

    private final BulletinBoard board;
    private final ElectionRepository elections;

    public ElectionSync(BulletinBoard board, ElectionRepository elections) {
        this.board = board;
        this.elections = elections;
    }

    @Scheduled(fixedDelayString = "${openurna.board.interval}")
    public void readElection() {
        try {
            board.currentElection().ifPresent(this::update);
        } catch (BulletinBoardException e) {
            LOG.warn(e.getMessage());
        }
    }

    private void update(PublishedElection published) {
        elections.save(new StoredElection(published.config().election(), published.config().tokenKey(),
                published.config().electionKey(), ElectionPhase.CONFIGURING));
        elections.advancePhase(published.electionId(), published.phase());
    }
}
