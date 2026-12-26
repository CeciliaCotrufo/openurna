package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectoralList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Seats to the lists with the D'Hondt method, then to the candidates with more
 * preferences in each list (art. 15 f of the Poliba regulation).
 * On a tie the first candidate of the list wins: the regulation also looks at
 * the less represented gender, which OpenUrna does not know.
 * If a list has fewer candidates than seats, the other seats stay vacant.
 */
public final class ListWithPreferenceRule implements CountingRule {

    @Override
    public ElectionResult tally(List<BallotOption> ballots, ElectionConfig config) {
        VoteCount count = VoteCount.of(ballots, config);
        Map<String, Integer> seats = ProportionalDHondtRule.assignSeats(count.byList(), config.seats());

        // The sort is stable: equal preferences keep the order of the list
        Comparator<String> byPreferences = Comparator.comparing(count.byCandidate()::get, Comparator.reverseOrder());
        List<String> elected = new ArrayList<>();
        for (ElectoralList list : config.lists()) {
            list.candidates().stream()
                    .map(candidate -> new BallotOption(list.id(), candidate.id()).id())
                    .sorted(byPreferences)
                    .limit(seats.get(list.id()))
                    .forEach(elected::add);
        }
        return count.withSeats(seats, elected);
    }
}
