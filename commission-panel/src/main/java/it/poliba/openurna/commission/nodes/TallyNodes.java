package it.poliba.openurna.commission.nodes;

import it.poliba.openurna.core.bulletin.client.BoardEntry;
import it.poliba.openurna.core.bulletin.payload.SealHashPayload;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * What the panel asks the scrutineer nodes during the tally (RF11): if their copy of the
 * board is the same, and if they already published their partial decryption.
 */
@Service
public class TallyNodes {

    private final ScrutineerNodes nodes;

    public TallyNodes(ScrutineerNodes nodes) {
        this.nodes = nodes;
    }

    /** Compares the SEAL read from the board with the one received by each node. */
    public List<NodeStatus<SealStatus>> sealStatus(String electionId, BoardEntry seal) {
        return nodes.ask(node -> compare(node, electionId, seal), SealStatus.UNREACHABLE);
    }

    private static SealStatus compare(ScrutineerNode node, String electionId, BoardEntry seal) {
        Optional<SealHashPayload> answer = node.seal(electionId);
        if (answer.isEmpty()) {
            return SealStatus.NOT_RECEIVED;
        }
        SealHashPayload received = answer.get();
        if (!electionId.equals(received.electionId()) || received.scrutineerIndex() != node.index()) {
            throw new NodeException("I dati dello scrutatore " + node.index() + " non riguardano questa elezione.");
        }
        boolean same = received.sealSequence() == seal.sequence() && seal.hash().equals(received.sealHash());
        return same ? SealStatus.CONFIRMED : SealStatus.DIFFERENT;
    }

    public List<NodeStatus<DecryptionStatus>> decryptionStatus(String electionId) {
        return nodes.ask(node -> node.decryptionStatus(electionId), DecryptionStatus.UNREACHABLE);
    }
}
