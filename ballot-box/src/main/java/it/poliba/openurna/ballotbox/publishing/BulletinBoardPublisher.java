package it.poliba.openurna.ballotbox.publishing;

import it.poliba.openurna.ballotbox.storage.BallotRepository;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ConcreteComponent role of the Decorator pattern: writes the ballots on the bulletin
 * board (RF6). A ballot already on the board can be sent again without duplicating it.
 */
@Component
public class BulletinBoardPublisher implements BallotPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(BulletinBoardPublisher.class);

    private final BulletinBoard board;
    private final BallotRepository ballots;

    public BulletinBoardPublisher(BulletinBoard board, BallotRepository ballots) {
        this.board = board;
        this.ballots = ballots;
    }

    /**
     * A refused ballot does not stop the others and is not sent again: sending it once
     * more would give the same answer. A missing board stops everything until the next round.
     */
    @Override
    public void publish(List<PendingBallot> pending) {
        for (PendingBallot ballot : pending) {
            try {
                board.publishJson(EntryType.VOTE, ballot.json());
                ballots.markPublished(ballot);
            } catch (BulletinBoardException e) {
                if (!e.isRefused()) {
                    throw e;
                }
                ballots.markRefused(ballot);
                LOG.error("A ballot was refused and the election cannot be sealed: {}", e.getMessage());
            }
        }
    }
}
