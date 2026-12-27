package it.poliba.openurna.identity.board;

import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.identity.token.TokenRefusedException;
import it.poliba.openurna.identity.token.TokenRefusedException.Reason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

/**
 * Last phase read from the bulletin board: tokens are issued only while the vote is open
 * (RF4, RF10). If the board is down the last known phase stays valid.
 */
@Service
public class VotingPhase {

    private static final Logger LOG = LoggerFactory.getLogger(VotingPhase.class);

    private final BulletinBoard board;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private volatile PublishedElection lastRead;

    public VotingPhase(BulletinBoard board) {
        this.board = board;
    }

    @Scheduled(fixedDelayString = "${openurna.board.phase-interval}")
    public void readPhase() {
        try {
            update(board.currentElection().orElse(null));
        } catch (BulletinBoardException e) {
            LOG.warn(e.getMessage());
        }
    }

    /** Waits for the tokens being issued: after a closing is recorded, no other token can appear. */
    private void update(PublishedElection election) {
        lock.writeLock().lock();
        try {
            lastRead = election;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Runs the action if the vote is open, and keeps it open until the action ends.
     *
     * @throws TokenRefusedException if the vote is not open
     */
    public <T> T whileOpen(String electionId, Supplier<T> action) {
        lock.readLock().lock();
        try {
            if (!isOpen(electionId)) {
                throw new TokenRefusedException(Reason.VOTE_NOT_OPEN);
            }
            return action.get();
        } finally {
            lock.readLock().unlock();
        }
    }

    public boolean isOpen(String electionId) {
        PublishedElection election = lastRead;
        return election != null
                && election.electionId().equals(electionId)
                && election.phase() == ElectionPhase.OPEN;
    }

    /** Configuration written by the commission; empty if this election is not on the board yet. */
    public Optional<ElectionConfig> config(String electionId) {
        return Optional.ofNullable(lastRead)
                .filter(election -> election.electionId().equals(electionId))
                .map(election -> election.config().election());
    }

    /** True from the closing on. */
    public boolean isClosed(String electionId) {
        PublishedElection election = lastRead;
        return election != null
                && election.electionId().equals(electionId)
                && election.phase().compareTo(ElectionPhase.OPEN) > 0;
    }
}
