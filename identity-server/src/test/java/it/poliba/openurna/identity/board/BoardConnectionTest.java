package it.poliba.openurna.identity.board;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.identity.ElectionNotPublishedException;
import it.poliba.openurna.identity.token.IssuedTokenRepository;
import it.poliba.openurna.identity.token.TokenRefusedException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoardConnectionTest {

    private static final String ID = "demo-2026";

    private final BulletinBoard board = mock(BulletinBoard.class);
    private final IssuedTokenRepository issuedTokens = mock(IssuedTokenRepository.class);
    private final VotingPhase phase = new VotingPhase(board);
    private final IssuedCountPublisher publisher = new IssuedCountPublisher(board, issuedTokens, phase, ID);

    private static Optional<PublishedElection> election(ElectionPhase phase) {
        ElectionConfig config = new ElectionConfig(ID, "Consiglio DEI", List.of("DEI"),
                List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
                Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
        return Optional.of(new PublishedElection(new ConfigPayload(config, new byte[0], null), phase));
    }

    @Test
    void voteIsOpenOnlyInTheOpenPhaseOfThisElection() {
        assertFalse(phase.isOpen(ID));

        when(board.currentElection()).thenReturn(election(ElectionPhase.OPEN), election(ElectionPhase.CLOSED));
        phase.readPhase();
        assertTrue(phase.isOpen(ID));
        assertFalse(phase.isOpen("other"));

        phase.readPhase();
        assertFalse(phase.isOpen(ID));
    }

    @Test
    void missingBoardKeepsTheLastPhase() {
        when(board.currentElection()).thenReturn(election(ElectionPhase.OPEN))
                .thenThrow(mock(BulletinBoardException.class));
        phase.readPhase();
        phase.readPhase();

        assertTrue(phase.isOpen(ID));
    }

    @Test
    void electorateComesFromThePublishedElection() {
        assertThrows(ElectionNotPublishedException.class,
                () -> new PublishedElectorate(phase, ID).departments());

        readPhase(ElectionPhase.CONFIGURING);
        assertEquals(Set.of("DEI"), new PublishedElectorate(phase, ID).departments());
        assertThrows(ElectionNotPublishedException.class,
                () -> new PublishedElectorate(phase, "other").departments());
    }

    private void readPhase(ElectionPhase current) {
        doReturn(election(current)).when(board).currentElection();
        phase.readPhase();
    }

    private void publish() {
        publisher.publishWhileOpen();
        publisher.publishFinalCount();
    }

    private void verifySent(int times, int count, boolean finalCount) {
        verify(board, times(times)).publish(EntryType.ISSUED_COUNT, new IssuedCountPayload(ID, count, finalCount));
    }

    @Test
    void countIsPublishedOnlyWhenItChanges() {
        when(issuedTokens.count(ID)).thenReturn(0, 3, 3, 4);
        readPhase(ElectionPhase.OPEN);

        publish();
        verify(board, never()).publish(any(), any());
        publish();
        publish();
        publish();

        verifySent(1, 3, false);
        verifySent(1, 4, false);
    }

    @Test
    void finalCountIsPublishedOnceAfterTheClosing() {
        when(issuedTokens.count(ID)).thenReturn(3);
        readPhase(ElectionPhase.OPEN);
        publish();
        readPhase(ElectionPhase.CLOSED);
        publish();
        readPhase(ElectionPhase.TALLYING);
        publish();

        verifySent(1, 3, false);
        verifySent(1, 3, true);
    }

    @Test
    void finalCountIsPublishedAlsoWithoutTokens() {
        readPhase(ElectionPhase.CLOSED);
        publish();

        verifySent(1, 0, true);
    }

    @Test
    void countIsSentAgainOnlyIfTheBoardWasDown() {
        BulletinBoardException refused = mock(BulletinBoardException.class);
        when(refused.isRefused()).thenReturn(true);
        when(issuedTokens.count(ID)).thenReturn(3, 3, 3, 4, 4);
        readPhase(ElectionPhase.OPEN);
        doThrow(mock(BulletinBoardException.class)).doNothing().doThrow(refused)
                .when(board).publish(any(), any());

        for (int i = 0; i < 5; i++) {
            publish();
        }

        verifySent(2, 3, false);
        verifySent(1, 4, false);
    }

    @Test
    void closingWaitsForTheTokensBeingIssued() throws Exception {
        readPhase(ElectionPhase.OPEN);
        doReturn(election(ElectionPhase.CLOSED)).when(board).currentElection();
        Thread closing = new Thread(phase::readPhase);

        phase.whileOpen(ID, () -> {
            closing.start();
            assertFalse(ends(closing, 200));
            assertFalse(phase.isClosed(ID));
            return null;
        });

        assertTrue(ends(closing, 5000));
        assertTrue(phase.isClosed(ID));
        assertThrows(TokenRefusedException.class, () -> phase.whileOpen(ID, () -> null));
    }

    private static boolean ends(Thread thread, long milliseconds) {
        try {
            return thread.join(Duration.ofMillis(milliseconds));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
