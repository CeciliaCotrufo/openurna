package it.poliba.openurna.core.tally;

import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;

import java.util.List;

/**
 * Strategy role: turns the anonymous votes into the result of the election (RF12).
 * The same votes always give the same result, so that anyone can repeat the
 * count (RNF4).
 */
public interface CountingRule {

    /**
     * @param ballots one option for each vote, in any order
     * @throws IllegalArgumentException if an option is not on the ballot paper
     */
    ElectionResult tally(List<BallotOption> ballots, ElectionConfig config);
}
