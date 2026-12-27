package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.payload.DkgMessage;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** Creates the key of an election together with the other nodes, when the panel asks for it (RF2). */
public class DkgService {

    private static final Logger LOG = LoggerFactory.getLogger(DkgService.class);

    private final int index;
    private final List<OtherNode> others;
    private final KeyShareStore keys;
    private final BulletinBoard board;
    private final Duration timeout;

    private volatile DkgAttempt current;

    DkgService(int index, List<OtherNode> others, KeyShareStore keys, BulletinBoard board, Duration timeout) {
        this.index = index;
        this.others = others;
        this.keys = keys;
        this.board = board;
        this.timeout = timeout;
    }

    /**
     * Starts an attempt and does not wait for its end. A new attempt cancels the key of the
     * previous one, until the key is published in CONFIG.
     */
    synchronized void start(DkgRequest request) {
        if (request.threshold() != majority()) {
            throw new DkgException(HttpStatus.BAD_REQUEST, "The threshold must be " + majority());
        }
        if (current != null && current.hasId(request.attemptId())) {
            return;
        }
        if (current != null && current.status() == DkgStatus.RUNNING) {
            throw new DkgException(HttpStatus.CONFLICT, "Another attempt is running");
        }
        if (isPublished(request.electionId())) {
            throw new DkgException(HttpStatus.CONFLICT, "The key of this election is already published");
        }
        keys.delete(request.electionId());
        DkgAttempt attempt = new DkgAttempt(request, index, others, timeout);
        current = attempt;
        Thread.ofVirtual().name("dkg").start(() -> complete(attempt));
    }

    /** @throws DkgException NOT_FOUND if the panel has not started this attempt here yet */
    void receive(DkgMessage message) {
        DkgAttempt attempt = current;
        if (attempt == null || !attempt.hasId(message.attemptId())) {
            throw new DkgException(HttpStatus.NOT_FOUND, "Unknown attempt");
        }
        attempt.receive(message);
    }

    DkgStatus status(String electionId) {
        DkgAttempt attempt = current;
        if (attempt != null && attempt.isFor(electionId)) {
            return attempt.status();
        }
        return keys.contains(electionId) ? DkgStatus.COMPLETED : DkgStatus.NOT_STARTED;
    }

    Optional<DkgPublicPayload> publicData(String electionId) {
        if (status(electionId) != DkgStatus.COMPLETED) {
            return Optional.empty();
        }
        return Optional.of(keys.load(electionId).publicData());
    }

    private void complete(DkgAttempt attempt) {
        try {
            keys.save(attempt.run());
            attempt.finish(DkgStatus.COMPLETED);
            LOG.info("Key generation completed");
        } catch (Exception e) {
            attempt.finish(DkgStatus.FAILED);
            LOG.warn("Key generation failed: {}", e.toString());
        }
    }

    /** More than half of the scrutineers: with a lower threshold too few of them could decrypt. */
    private int majority() {
        return (others.size() + 1) / 2 + 1;
    }

    private boolean isPublished(String electionId) {
        return board.currentElection().filter(election -> election.electionId().equals(electionId)).isPresent();
    }
}