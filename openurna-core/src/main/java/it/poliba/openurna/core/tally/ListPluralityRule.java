package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One seat to the most voted list, whatever the number of seats in the
 * configuration. On a tie the first list on the ballot paper wins.
 */
public final class ListPluralityRule implements CountingRule {

    @Override
    public ElectionResult tally(List<BallotOption> ballots, ElectionConfig config) {
        VoteCount count = VoteCount.of(ballots, config);
        Map<String, Integer> seats = new LinkedHashMap<>();
        String winner = null;
        int highest = 0;
        for (Map.Entry<String, Integer> list : count.byList().entrySet()) {
            seats.put(list.getKey(), 0);
            if (list.getValue() > highest) {
                winner = list.getKey();
                highest = list.getValue();
            }
        }
        if (winner != null) {
            seats.put(winner, 1);
        }
        return count.withSeats(seats, List.of());
    }
}
