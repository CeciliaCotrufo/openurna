package it.poliba.openurna.commission;

import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.election.IllegalPhaseException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectionPanelServiceTest {

    private final InMemoryElectionBoard board = new InMemoryElectionBoard();
    private final ElectionPanelService service = new ElectionPanelService(board);

    private static ElectionConfig config(String title) {
        return new ElectionConfig("demo-2026", title, List.of("DEI"),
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
}
