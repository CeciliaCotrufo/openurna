package it.poliba.openurna.scrutineer.dkg;

/**
 * Request of the commission panel to create the key of an election.
 *
 * @param threshold scrutineers needed to decrypt
 * @param attemptId different every time the panel starts the generation, equal for all the nodes
 */
record DkgRequest(String electionId, int threshold, String attemptId) {

    DkgRequest {
        if (electionId == null || electionId.isBlank() || attemptId == null || attemptId.isBlank()) {
            throw new IllegalArgumentException("electionId and attemptId are required");
        }
    }
}