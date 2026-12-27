package it.poliba.openurna.commission;

import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.ElectionResult;

import java.util.ArrayList;
import java.util.List;

/**
 * One line of the results: a list with its seats, or one of its candidates.
 *
 * @param seats seats of the list; null for a candidate
 */
public record ResultRow(String name, int votes, Integer seats, boolean elected) {

    static List<ResultRow> of(ElectionConfig config, ElectionResult result) {
        List<ResultRow> rows = new ArrayList<>();
        for (ElectoralList list : config.lists()) {
            rows.add(new ResultRow(list.name(), result.votesByList().get(list.id()),
                    result.seatsByList().get(list.id()), false));
            for (Candidate candidate : list.candidates()) {
                String id = new BallotOption(list.id(), candidate.id()).id();
                rows.add(new ResultRow(candidate.name(), result.votesByCandidate().get(id), null,
                        result.electedCandidates().contains(id)));
            }
        }
        return rows;
    }
}
