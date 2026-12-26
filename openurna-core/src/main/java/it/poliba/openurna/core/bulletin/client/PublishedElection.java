package it.poliba.openurna.core.bulletin.client;

import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.election.ElectionPhase;

/** The election as written on the bulletin board: its configuration and its last phase. */
public record PublishedElection(ConfigPayload config, ElectionPhase phase) {

    public String electionId() {
        return config.election().electionId();
    }
}
