package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Seats shared among the lists with the D'Hondt method, as in art. 15 c-e of the
 * Poliba student election regulation (D.R. 1278/2025): the votes of each list are
 * divided by 1, 2, 3... and the highest quotients take the seats.
 */
public final class ProportionalDHondtRule implements CountingRule {

    /**
     * Highest quotient first; on a tie the list with fewer votes (art. 15 d).
     * The sort is stable, so lists with the same votes stay in ballot paper order.
     */
    private static final Comparator<Quotient> RANKING =
            Comparator.<Quotient>naturalOrder().reversed().thenComparingInt(Quotient::votes);

    @Override
    public ElectionResult tally(List<BallotOption> ballots, ElectionConfig config) {
        VoteCount count = VoteCount.of(ballots, config);
        return count.withSeats(assignSeats(count.byList(), config.seats()), List.of());
    }

    static Map<String, Integer> assignSeats(Map<String, Integer> votesByList, int seats) {
        Map<String, Integer> seatsByList = new LinkedHashMap<>();
        List<Quotient> quotients = new ArrayList<>();
        votesByList.forEach((listId, votes) -> {
            seatsByList.put(listId, 0);
            // A list without votes never gets a seat
            for (int divisor = 1; votes > 0 && divisor <= seats; divisor++) {
                quotients.add(new Quotient(listId, votes, divisor));
            }
        });
        quotients.stream().sorted(RANKING).limit(seats)
                .forEach(quotient -> seatsByList.merge(quotient.listId(), 1, Integer::sum));
        return seatsByList;
    }

    private record Quotient(String listId, int votes, int divisor) implements Comparable<Quotient> {

        /** Compares the two fractions without decimals, so there are no rounding errors. */
        @Override
        public int compareTo(Quotient other) {
            return Long.compare((long) votes * other.divisor, (long) other.votes * divisor);
        }
    }
}
