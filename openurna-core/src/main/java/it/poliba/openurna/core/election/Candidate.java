package it.poliba.openurna.core.election;

/**
 * A candidate of an electoral list. The id is unique within the list.
 */
public record Candidate(String id, String name) {

    public Candidate {
        BallotOption.requireValidId(id);
        ElectionConfig.requireText(name, "candidate name");
    }
}
