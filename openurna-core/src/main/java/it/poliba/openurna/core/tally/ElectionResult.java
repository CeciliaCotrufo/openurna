package it.poliba.openurna.core.tally;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Result of the count. The maps contain every list and candidate, also with
 * zero votes, in ballot paper order.
 *
 * @param votesByList       votes of each list id, including those with a preference
 * @param votesByCandidate  preferences of each candidate, by option id ("listId:candidateId")
 * @param blankVotes        number of blank ballots
 * @param seatsByList       seats assigned to each list id
 * @param electedCandidates option ids of the elected candidates; empty when the
 *                          rule only assigns seats to the lists
 */
public record ElectionResult(
        Map<String, Integer> votesByList,
        Map<String, Integer> votesByCandidate,
        int blankVotes,
        Map<String, Integer> seatsByList,
        List<String> electedCandidates) {

    public ElectionResult {
        votesByList = orderedCopy(votesByList);
        votesByCandidate = orderedCopy(votesByCandidate);
        seatsByList = orderedCopy(seatsByList);
        electedCandidates = List.copyOf(electedCandidates);
    }

    // Map.copyOf would lose the ballot paper order
    private static Map<String, Integer> orderedCopy(Map<String, Integer> map) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }
}
