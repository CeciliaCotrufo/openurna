package it.poliba.openurna.ballotbox.publishing;

import it.poliba.openurna.ballotbox.storage.BallotRepository;
import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.ballotbox.storage.StoredElection;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.election.ElectionPhase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.InstantSource;

/**
 * Publishes the ballots waiting in ballot-db: Client role of the Decorator pattern.
 * While the vote is open the ballots are delayed and grouped. After the closing all the
 * remaining ones are published at once, and then the election is sealed (RF10).
 */
@Service
public class PublishingService {

    private static final Logger LOG = LoggerFactory.getLogger(PublishingService.class);

    private final ElectionRepository elections;
    private final BallotRepository ballots;
    private final BulletinBoard board;
    private final BallotPublisher whileOpen;
    private final BallotPublisher afterClosing;

    public PublishingService(ElectionRepository elections, BallotRepository ballots, BulletinBoard board,
                             BulletinBoardPublisher publisher, PublishingProperties properties) {
        this.elections = elections;
        this.ballots = ballots;
        this.board = board;
        this.whileOpen = new RandomDelayPublisher(
                new BatchingPublisher(publisher, properties.minBatch()), InstantSource.system());
        this.afterClosing = new BatchingPublisher(publisher, 1);
    }

    /**
     * What is not published because the board is down is tried again at the next round.
     * The seal is tried again also if refused: the board may still be waiting for the last
     * ISSUED_COUNT.
     */
    @Scheduled(fixedDelayString = "${openurna.board.interval}")
    @Transactional
    public void publishWaitingBallots() {
        if (!elections.tryLockPublishing()) {
            return;
        }
        try {
            elections.findNotSealed().forEach(this::publish);
        } catch (BulletinBoardException e) {
            LOG.warn(e.getMessage());
        }
    }

    private void publish(StoredElection election) {
        String electionId = election.config().electionId();
        if (election.phase() == ElectionPhase.OPEN) {
            whileOpen.publish(ballots.findPending(electionId));
            return;
        }
        afterClosing.publish(ballots.findPending(electionId));
        if (ballots.areAllPublished(electionId)) {
            board.publish(EntryType.SEAL, new SealPayload(electionId, ballots.count(electionId)));
            elections.markSealed(electionId);
        }
    }
}
