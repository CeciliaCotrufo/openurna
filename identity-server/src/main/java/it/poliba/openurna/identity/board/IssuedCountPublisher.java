package it.poliba.openurna.identity.board;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.identity.token.IssuedTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Publishes how many tokens were issued, never to whom (RNF3). After the closing it
 * publishes the final number, that the board waits for before the SEAL entry (RF10).
 */
@Service
public class IssuedCountPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(IssuedCountPublisher.class);

    private final BulletinBoard board;
    private final IssuedTokenRepository issuedTokens;
    private final VotingPhase votingPhase;
    private final String electionId;
    private IssuedCountPayload lastSent;

    public IssuedCountPublisher(BulletinBoard board, IssuedTokenRepository issuedTokens, VotingPhase votingPhase,
                                @Value("${openurna.election.id}") String electionId) {
        this.board = board;
        this.issuedTokens = issuedTokens;
        this.votingPhase = votingPhase;
        this.electionId = electionId;
        this.lastSent = new IssuedCountPayload(electionId, 0, false);
    }

    @Scheduled(fixedDelayString = "${openurna.board.count-interval}")
    public synchronized void publishWhileOpen() {
        if (votingPhase.isOpen(electionId)) {
            publishIfChanged(false);
        }
    }

    /** Checked more often: the election cannot be sealed until this number is on the board. */
    @Scheduled(fixedDelayString = "${openurna.board.phase-interval}")
    public synchronized void publishFinalCount() {
        if (votingPhase.isClosed(electionId)) {
            publishIfChanged(true);
        }
    }

    /** After a restart the same number can be sent again: the board does not duplicate it. */
    private void publishIfChanged(boolean finalCount) {
        IssuedCountPayload count = new IssuedCountPayload(electionId, issuedTokens.count(electionId), finalCount);
        if (count.equals(lastSent)) {
            return;
        }
        try {
            board.publish(EntryType.ISSUED_COUNT, count);
            lastSent = count;
        } catch (BulletinBoardException e) {
            LOG.warn(e.getMessage());
            if (e.isRefused()) {
                // The answer would not change: only a different number is worth sending
                lastSent = count;
            }
        }
    }
}
