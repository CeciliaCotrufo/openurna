package it.poliba.openurna.ballotbox.publishing;

import it.poliba.openurna.ballotbox.SampleBallots;
import it.poliba.openurna.ballotbox.TestDatabase;
import it.poliba.openurna.ballotbox.storage.BallotRepository;
import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.ballotbox.storage.StoredElection;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.election.ElectionPhase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
@Import(TestDatabase.class)
class PublishingServiceTest {

    private static final String ID = SampleBallots.CONFIG.electionId();
    private static final byte[] TOKEN_KEY = SampleBallots.TOKEN_KEY.getPublic().getEncoded();

    @Autowired
    private PublishingService service;
    @Autowired
    private ElectionSync sync;
    @Autowired
    private BallotRepository ballots;
    @Autowired
    private ElectionRepository elections;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private TransactionTemplate transaction;
    @MockitoBean
    private BulletinBoard board;

    @BeforeEach
    void openElection() {
        jdbc.sql("TRUNCATE election CASCADE").update();
        elections.save(SampleBallots.election(ElectionPhase.OPEN));
    }

    private void vote(int number) {
        for (int i = 0; i < number; i++) {
            ballots.save(SampleBallots.ballot(), SampleBallots.token());
        }
    }

    private void makeAllDue() {
        jdbc.sql("UPDATE ballot SET publish_at = now() - INTERVAL '1 second'").update();
    }

    private static BulletinBoardException failure(boolean refused) {
        BulletinBoardException failure = mock(BulletinBoardException.class);
        when(failure.isRefused()).thenReturn(refused);
        return failure;
    }

    @Test
    void openElectionPublishesOnlyDueAndGroupedBallots() {
        vote(5);
        service.publishWaitingBallots();
        verifyNoInteractions(board);

        makeAllDue();
        service.publishWaitingBallots();
        service.publishWaitingBallots();

        verify(board, times(5)).publishJson(eq(EntryType.VOTE), any());
        assertTrue(ballots.findPending(ID).isEmpty());
        assertEquals(5, ballots.count(ID));
    }

    @Test
    void closingPublishesTheRemainingBallotsAndThenTheSeal() {
        vote(2);
        elections.advancePhase(ID, ElectionPhase.CLOSED);

        service.publishWaitingBallots();
        service.publishWaitingBallots();

        var order = inOrder(board);
        order.verify(board, times(2)).publishJson(eq(EntryType.VOTE), any());
        order.verify(board).publish(EntryType.SEAL, new SealPayload(ID, 2));
        order.verifyNoMoreInteractions();
    }

    @Test
    void boardDownLosesNothing() {
        vote(3);
        elections.advancePhase(ID, ElectionPhase.CLOSED);
        BulletinBoardException down = failure(false);
        doNothing().doThrow(down).doNothing().when(board).publishJson(eq(EntryType.VOTE), any());

        service.publishWaitingBallots();
        assertEquals(2, ballots.findPending(ID).size());
        verify(board, never()).publish(eq(EntryType.SEAL), any());

        service.publishWaitingBallots();
        verify(board, times(4)).publishJson(eq(EntryType.VOTE), any());
        verify(board).publish(EntryType.SEAL, new SealPayload(ID, 3));
    }

    @Test
    void refusedBallotIsNotSentAgainAndStopsTheSeal() {
        vote(2);
        elections.advancePhase(ID, ElectionPhase.CLOSED);
        BulletinBoardException refused = failure(true);
        doThrow(refused).doNothing().when(board).publishJson(eq(EntryType.VOTE), any());

        service.publishWaitingBallots();
        service.publishWaitingBallots();

        verify(board, times(2)).publishJson(eq(EntryType.VOTE), any());
        verify(board, never()).publish(eq(EntryType.SEAL), any());
        assertEquals(2, ballots.count(ID));
    }

    @Test
    void refusedSealIsTriedAgain() {
        elections.advancePhase(ID, ElectionPhase.CLOSED);
        BulletinBoardException refused = failure(true);
        doThrow(refused).doNothing().when(board).publish(eq(EntryType.SEAL), any());

        service.publishWaitingBallots();
        assertEquals(1, elections.findNotSealed().size());
        service.publishWaitingBallots();
        assertTrue(elections.findNotSealed().isEmpty());
    }

    @Test
    void onlyOneReplicaPublishes() throws Exception {
        vote(1);
        elections.advancePhase(ID, ElectionPhase.CLOSED);
        try (ExecutorService otherReplica = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(status -> {
                assertTrue(elections.tryLockPublishing());
                try {
                    otherReplica.submit(service::publishWaitingBallots).get(5, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        verifyNoInteractions(board);
    }

    @Test
    void electionAndPhaseAreCopiedFromTheBoard() {
        jdbc.sql("TRUNCATE election CASCADE").update();
        ConfigPayload config = new ConfigPayload(SampleBallots.CONFIG, TOKEN_KEY, SampleBallots.ELECTION_KEY);
        when(board.currentElection()).thenReturn(
                Optional.of(new PublishedElection(config, ElectionPhase.CONFIGURING)),
                Optional.of(new PublishedElection(config, ElectionPhase.OPEN)));

        sync.readElection();
        assertEquals(ElectionPhase.CONFIGURING, elections.find(ID).orElseThrow().phase());
        sync.readElection();

        StoredElection stored = elections.find(ID).orElseThrow();
        assertEquals(ElectionPhase.OPEN, stored.phase());
        assertEquals(SampleBallots.CONFIG, stored.config());
        assertArrayEquals(TOKEN_KEY, stored.tokenKey());
        assertEquals(SampleBallots.ELECTION_KEY, stored.electionKey());
    }

    @Test
    void missingBoardKeepsTheLastPhase() {
        BulletinBoardException down = failure(false);
        when(board.currentElection()).thenThrow(down);

        sync.readElection();

        assertEquals(ElectionPhase.OPEN, elections.find(ID).orElseThrow().phase());
    }
}
