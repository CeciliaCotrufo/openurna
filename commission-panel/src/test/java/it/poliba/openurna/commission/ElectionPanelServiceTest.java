package it.poliba.openurna.commission;

import it.poliba.openurna.commission.nodes.KeyGenerationService;
import it.poliba.openurna.commission.nodes.NodeException;
import it.poliba.openurna.commission.tally.TallyService;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.election.IllegalPhaseException;
import it.poliba.openurna.core.tally.ElectionResult;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ElectionPanelServiceTest {

    private final InMemoryElectionBoard board = new InMemoryElectionBoard();
    private final KeyGenerationService keyGeneration = mock(KeyGenerationService.class);
    private final TallyService tally = mock(TallyService.class);
    private final ElectionPanelService service = new ElectionPanelService(board, keyGeneration, tally);

    private static ElectionConfig config(String title) {
        return config("demo-2026", title);
    }

    private static ElectionConfig config(String electionId, String title) {
        return new ElectionConfig(electionId, title, List.of("DEI"),
                List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
                Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
    }

    @Test
    void draftIsNotOnTheBoard() {
        service.configure(config("Prima"));
        service.configure(config("Seconda"));

        assertEquals("Seconda", service.current().config().title());
        assertFalse(service.isPublished());
        assertTrue(board.current().isEmpty());
    }

    @Test
    void publishedConfigurationCannotChange() {
        service.configure(config("Prima"));
        service.publishConfig();

        assertThrows(IllegalStateException.class, () -> service.configure(config("Seconda")));
        assertThrows(IllegalStateException.class, service::publishConfig);
        assertEquals("Prima", service.current().config().title());
    }

    @Test
    void keyIsCreatedOnlyForAnElectionBeingPrepared() {
        assertThrows(IllegalStateException.class, service::startKeyGeneration);

        service.configure(config("Prima"));
        service.startKeyGeneration();
        verify(keyGeneration).start("demo-2026");

        service.publishConfig();
        assertThrows(IllegalStateException.class, service::startKeyGeneration);
    }

    @Test
    void withoutTheKeyNothingIsPublished() {
        service.configure(config("Prima"));
        when(keyGeneration.keys("demo-2026")).thenThrow(new NodeException("Chiavi diverse"));

        assertThrows(NodeException.class, service::publishConfig);

        assertTrue(board.current().isEmpty());
        assertEquals("Prima", service.current().config().title());
    }

    @Test
    void phaseChangesAreWrittenOnTheBoard() {
        service.configure(config("Prima"));
        service.publishConfig();
        assertEquals(ElectionPhase.CONFIGURING, board.current().orElseThrow().phase());

        service.open();
        assertEquals(ElectionPhase.OPEN, board.current().orElseThrow().phase());
        service.close();
        assertEquals(ElectionPhase.CLOSED, board.current().orElseThrow().phase());
    }

    @Test
    void operationsInTheWrongPhaseChangeNothing() {
        assertThrows(IllegalStateException.class, service::publishConfig);
        service.configure(config("Prima"));
        assertThrows(IllegalStateException.class, service::open);
        service.publishConfig();

        assertThrows(IllegalPhaseException.class, service::close);
        assertEquals(ElectionPhase.CONFIGURING, board.current().orElseThrow().phase());
    }

    /** The board already has the result, but the change of phase after it failed. */
    @Test
    void publicationOfTheResultCanBeRepeated() {
        service.configure(config("Prima"));
        service.publishConfig();
        board.publishPhaseChange("demo-2026", ElectionPhase.TALLYING);
        board.publishResult("demo-2026", new ElectionResult(Map.of(), Map.of(), 0, Map.of(), List.of()));

        service.publishResults();

        assertEquals(ElectionPhase.PUBLISHED, board.current().orElseThrow().phase());
        verify(tally, never()).count("demo-2026");
    }

    @Test
    void nextElectionStartsAfterTheResults() {
        service.configure(config("Prima"));
        service.publishConfig();
        board.publishPhaseChange("demo-2026", ElectionPhase.TALLYING);
        assertFalse(service.canConfigure());
        assertThrows(IllegalStateException.class, () -> service.configure(config("demo-2027", "Seconda")));

        board.publishPhaseChange("demo-2026", ElectionPhase.PUBLISHED);
        assertTrue(service.isPublished());
        assertTrue(service.draftConfig().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.configure(config("Stesso id")));

        service.configure(config("demo-2027", "Seconda"));
        assertEquals("Seconda", service.current().config().title());
        assertFalse(service.isPublished());

        service.publishConfig();
        assertEquals("demo-2027", board.current().orElseThrow().config().electionId());
        assertTrue(service.isPublished());
        assertFalse(service.canConfigure());
    }

    /** The answer of the board was lost: the draft is still here, but the election is already public. */
    @Test
    void publishedDraftDoesNotHideTheElection() {
        service.configure(config("Prima"));
        board.publishConfig(config("Prima"), null);

        for (ElectionPhase phase : ElectionPhase.values()) {
            board.publishPhaseChange("demo-2026", phase);
            assertTrue(service.isPublished());
            assertEquals(phase, service.current().phase());
        }
    }
}
