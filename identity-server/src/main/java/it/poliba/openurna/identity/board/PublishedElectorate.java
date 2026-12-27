package it.poliba.openurna.identity.board;

import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.identity.ElectionNotPublishedException;
import it.poliba.openurna.identity.ElectorateCriteria;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Electorate criteria written by the commission in the CONFIG entry: everybody can read
 * them on the bulletin board, and this server cannot change them (RNF3).
 */
@Component
public class PublishedElectorate implements ElectorateCriteria {

    private final VotingPhase votingPhase;
    private final String electionId;

    public PublishedElectorate(VotingPhase votingPhase, @Value("${openurna.election.id}") String electionId) {
        this.votingPhase = votingPhase;
        this.electionId = electionId;
    }

    @Override
    public Set<String> departments() {
        ElectionConfig election = votingPhase.config(electionId)
                .orElseThrow(() -> new ElectionNotPublishedException(electionId));
        return Set.copyOf(election.departments());
    }
}
