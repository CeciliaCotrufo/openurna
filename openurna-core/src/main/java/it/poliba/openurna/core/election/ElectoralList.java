package it.poliba.openurna.core.election;

import java.util.List;

/**
 * A list competing in the election, with its candidates in ballot paper order.
 */
public record ElectoralList(String id, String name, List<Candidate> candidates) {

    public ElectoralList {
        BallotOption.requireValidId(id);
        if (id.equalsIgnoreCase(BallotOption.BLANK_ID)) {
            throw new IllegalArgumentException("The id " + id + " is reserved for the blank ballot");
        }
        ElectionConfig.requireText(name, "list name");
        candidates = List.copyOf(candidates);
        ElectionConfig.requireDistinct(candidates.stream().map(Candidate::id).toList(), "candidate id");
    }
}
