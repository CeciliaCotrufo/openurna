package it.poliba.openurna.core.election;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectionConfigTest {

    private static final Instant OPENING = Instant.parse("2027-03-01T08:00:00Z");
    private static final Instant CLOSING = Instant.parse("2027-03-02T18:00:00Z");

    private static final ElectoralList LIST_A = new ElectoralList("lista-a", "Lista A",
            List.of(new Candidate("rossi", "Rossi"), new Candidate("verdi", "Verdi")));
    private static final ElectoralList LIST_B = new ElectoralList("lista-b", "Lista B",
            List.of(new Candidate("rossi", "Rossi")));

    static ElectionConfig sampleConfig() {
        return config(List.of(LIST_A, LIST_B), 3, CLOSING);
    }

    private static ElectionConfig config(List<ElectoralList> lists, int seats, Instant closesAt) {
        return new ElectionConfig("demo-2026", "Consiglio di Dipartimento", List.of("DEI"),
                lists, seats, OPENING, closesAt, "LIST_PLURALITY");
    }

    @Test
    void optionsFollowTheConfigurationAndEndWithBlank() {
        List<String> ids = sampleConfig().options().stream().map(BallotOption::id).toList();

        assertEquals(List.of("lista-a", "lista-a:rossi", "lista-a:verdi",
                "lista-b", "lista-b:rossi", "BLANK"), ids);
    }

    @Test
    void blankOptionIsRecognised() {
        assertEquals("BLANK", BallotOption.BLANK.id());
        assertTrue(BallotOption.BLANK.isBlank());
        assertThrows(IllegalArgumentException.class, () -> new BallotOption("BLANK", "rossi"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "a:b", "lista a", "università"})
    void invalidIdsAreRefused(String id) {
        assertThrows(IllegalArgumentException.class, () -> new Candidate(id, "Rossi"));
        assertThrows(IllegalArgumentException.class, () -> new ElectoralList(id, "Lista", List.of()));
        assertThrows(IllegalArgumentException.class, () -> new BallotOption("lista-a", id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"BLANK", "blank"})
    void blankCannotBeAListId(String id) {
        assertThrows(IllegalArgumentException.class, () -> new ElectoralList(id, "Lista", List.of()));
    }

    @Test
    void duplicateIdsAreRefused() {
        Candidate rossi = new Candidate("rossi", "Rossi");

        assertThrows(IllegalArgumentException.class, () -> config(List.of(LIST_A, LIST_A), 3, CLOSING));
        assertThrows(IllegalArgumentException.class,
                () -> new ElectoralList("lista-c", "Lista C", List.of(rossi, rossi)));
    }

    @Test
    void impossibleConfigurationsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> config(List.of(), 3, CLOSING));
        assertThrows(IllegalArgumentException.class, () -> config(List.of(LIST_A), 0, CLOSING));
        assertThrows(IllegalArgumentException.class, () -> config(List.of(LIST_A), 3, OPENING));
    }

    @Test
    void configurationCannotBeChangedFromOutside() {
        List<ElectoralList> lists = new ArrayList<>(List.of(LIST_A));
        ElectionConfig config = config(lists, 3, CLOSING);

        lists.add(LIST_B);

        assertEquals(List.of(LIST_A), config.lists());
        assertThrows(UnsupportedOperationException.class, () -> config.lists().add(LIST_B));
    }
}
