package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Votes of each list and candidate, common to all the counting rules.
 * A preference is also a vote for the list.
 */
record VoteCount(Map<String, Integer> byList, Map<String, Integer> byCandidate, int blank) {

    static VoteCount of(List<BallotOption> ballots, ElectionConfig config) {
        Map<BallotOption, Integer> totals = new LinkedHashMap<>();
        config.options().forEach(option -> totals.put(option, 0));
        for (BallotOption ballot : ballots) {
            if (!totals.containsKey(ballot)) {
                throw new IllegalArgumentException("Option not on the ballot paper: " + ballot);
            }
            totals.merge(ballot, 1, Integer::sum);
        }

        Map<String, Integer> byList = new LinkedHashMap<>();
        Map<String, Integer> byCandidate = new LinkedHashMap<>();
        totals.forEach((option, votes) -> {
            if (!option.isBlank()) {
                byList.merge(option.listId(), votes, Integer::sum);
                if (option.candidateId() != null) {
                    byCandidate.put(option.id(), votes);
                }
            }
        });
        return new VoteCount(byList, byCandidate, totals.get(BallotOption.BLANK));
    }

    ElectionResult withSeats(Map<String, Integer> seatsByList, List<String> electedCandidates) {
        return new ElectionResult(byList, byCandidate, blank, seatsByList, electedCandidates);
    }
}
