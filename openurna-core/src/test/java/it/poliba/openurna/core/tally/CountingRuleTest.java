package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectoralList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CountingRuleTest {

    private static final CountingRule PLURALITY = new ListPluralityRule();
    private static final CountingRule DHONDT = new ProportionalDHondtRule();
    private static final CountingRule PREFERENCE = new ListWithPreferenceRule();

    /** Lists a, b, c and d; each one has the candidates 1, 2 and 3. */
    private static ElectionConfig config(int seats) {
        List<Candidate> candidates = List.of(
                new Candidate("1", "Uno"), new Candidate("2", "Due"), new Candidate("3", "Tre"));
        List<ElectoralList> lists = List.of(
                new ElectoralList("a", "Lista A", candidates), new ElectoralList("b", "Lista B", candidates),
                new ElectoralList("c", "Lista C", candidates), new ElectoralList("d", "Lista D", candidates));
        return new ElectionConfig("demo-2026", "Consiglio", List.of("DEI"), lists, seats,
                Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
    }

    private static List<BallotOption> listVotes(int a, int b, int c, int d) {
        List<BallotOption> ballots = new ArrayList<>();
        ballots.addAll(votes(a, "a", null));
        ballots.addAll(votes(b, "b", null));
        ballots.addAll(votes(c, "c", null));
        ballots.addAll(votes(d, "d", null));
        return ballots;
    }

    private static List<BallotOption> votes(int number, String listId, String candidateId) {
        return Collections.nCopies(number, new BallotOption(listId, candidateId));
    }

    private static Map<String, Integer> perList(int a, int b, int c, int d) {
        return Map.of("a", a, "b", b, "c", c, "d", d);
    }

    @Test
    void votesOfListsCandidatesAndBlankAreCounted() {
        List<BallotOption> ballots = new ArrayList<>(listVotes(1, 0, 2, 0));
        ballots.addAll(votes(3, "a", "2"));
        ballots.add(BallotOption.BLANK);

        ElectionResult result = PLURALITY.tally(ballots, config(1));

        assertEquals(perList(4, 0, 2, 0), result.votesByList());
        assertEquals(3, result.votesByCandidate().get("a:2"));
        assertEquals(0, result.votesByCandidate().get("c:1"));
        assertEquals(1, result.blankVotes());
        assertEquals(List.of("a", "b", "c", "d"), List.copyOf(result.votesByList().keySet()));
    }

    @Test
    void unknownOptionIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> DHONDT.tally(votes(1, "x", null), config(1)));
        assertThrows(IllegalArgumentException.class, () -> DHONDT.tally(votes(1, "a", "9"), config(1)));
    }

    @Test
    void pluralityGivesOneSeatToTheMostVotedList() {
        assertEquals(perList(0, 1, 0, 0), PLURALITY.tally(listVotes(3, 5, 4, 0), config(3)).seatsByList());
        assertEquals(perList(0, 1, 0, 0), PLURALITY.tally(listVotes(3, 5, 5, 0), config(3)).seatsByList());
    }

    @Test
    void dHondtSharesTheSeatsInProportion() {
        // Quotients: a 100 50 33.3 25, b 80 40 26.7, c 30
        ElectionResult result = DHONDT.tally(listVotes(100, 80, 30, 20), config(8));

        assertEquals(perList(4, 3, 1, 0), result.seatsByList());
        assertEquals(List.of(), result.electedCandidates());
    }

    @ParameterizedTest
    @CsvSource({
            // 4/2 = 2/1: the last seat goes to b, which has fewer votes (art. 15 d)
            "4, 2, 2, 1, 1",
            // 9/3 = 3/1
            "9, 3, 3, 2, 1",
            // Same votes: ballot paper order
            "5, 5, 1, 1, 0",
            "5, 5, 3, 2, 1"
    })
    void dHondtTies(int votesA, int votesB, int seats, int seatsA, int seatsB) {
        ElectionResult result = DHONDT.tally(listVotes(votesA, votesB, 0, 0), config(seats));

        assertEquals(perList(seatsA, seatsB, 0, 0), result.seatsByList());
    }

    @Test
    void preferencesChooseTheElectedCandidates() {
        List<BallotOption> ballots = new ArrayList<>(votes(2, "a", null));
        ballots.addAll(votes(1, "a", "1"));
        ballots.addAll(votes(3, "a", "3"));
        ballots.addAll(votes(2, "a", "2"));
        ballots.addAll(votes(3, "b", "2"));

        ElectionResult result = PREFERENCE.tally(ballots, config(3));

        assertEquals(perList(2, 1, 0, 0), result.seatsByList());
        assertEquals(List.of("a:3", "a:2", "b:2"), result.electedCandidates());
    }

    @Test
    void preferenceTieFollowsTheOrderOfTheList() {
        List<BallotOption> ballots = new ArrayList<>(votes(2, "a", "3"));
        ballots.addAll(votes(2, "a", "2"));

        assertEquals(List.of("a:2"), PREFERENCE.tally(ballots, config(1)).electedCandidates());
    }

    @Test
    void seatsWithoutCandidatesStayVacant() {
        ElectionResult result = PREFERENCE.tally(votes(5, "a", "1"), config(5));

        assertEquals(perList(5, 0, 0, 0), result.seatsByList());
        assertEquals(List.of("a:1", "a:2", "a:3"), result.electedCandidates());
    }

    @ParameterizedTest
    @ValueSource(strings = {"LIST_PLURALITY", "PROPORTIONAL_DHONDT", "LIST_WITH_PREFERENCE"})
    void onlyBlankBallotsAssignNoSeat(String rule) {
        ElectionResult result = new CountingRuleRegistry().get(rule)
                .tally(List.of(BallotOption.BLANK, BallotOption.BLANK), config(3));

        assertEquals(2, result.blankVotes());
        assertEquals(perList(0, 0, 0, 0), result.seatsByList());
        assertEquals(List.of(), result.electedCandidates());
    }

    @Test
    void theOrderOfTheBallotsDoesNotMatter() {
        List<BallotOption> ballots = new ArrayList<>(listVotes(4, 2, 2, 1));
        ballots.addAll(votes(2, "a", "2"));
        ElectionResult expected = PREFERENCE.tally(ballots, config(3));

        Collections.shuffle(ballots, new Random(1));

        assertEquals(expected, PREFERENCE.tally(ballots, config(3)));
    }

    @Test
    void registryFindsTheRuleByName() {
        CountingRuleRegistry registry = new CountingRuleRegistry();

        assertInstanceOf(ListPluralityRule.class, registry.get("LIST_PLURALITY"));
        assertInstanceOf(ProportionalDHondtRule.class, registry.get("PROPORTIONAL_DHONDT"));
        assertInstanceOf(ListWithPreferenceRule.class, registry.get("LIST_WITH_PREFERENCE"));
        assertThrows(IllegalArgumentException.class, () -> registry.get("OTHER"));
    }
}
