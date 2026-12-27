package it.poliba.openurna.commission.nodes;

import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Asks the scrutineer nodes to create together the key of the election (RF2). The nodes
 * exchange the secret shares among themselves: the panel only starts them and reads the result.
 */
@Service
public class KeyGenerationService {

    private final ScrutineerNodes nodes;

    public KeyGenerationService(ScrutineerNodes nodes) {
        this.nodes = nodes;
    }

    /** Scrutineers needed to decrypt: more than half, so 2 of 3. */
    private int threshold() {
        return nodes.list().size() / 2 + 1;
    }

    /** Status of every node. */
    public List<NodeStatus<DkgStatus>> status(String electionId) {
        return nodes.ask(node -> node.dkgStatus(electionId), DkgStatus.UNREACHABLE);
    }

    /**
     * Starts the generation on all the nodes. It needs every one of them, so if one is missing
     * nothing starts; after a failure it can be started again, as a new attempt.
     */
    public void start(String electionId) {
        List<NodeStatus<DkgStatus>> current = status(electionId);
        if (!canStart(current)) {
            throw new NodeException("La creazione della chiave non può partire adesso: "
                    + "controlla lo stato degli scrutatori.");
        }
        String attemptId = UUID.randomUUID().toString();
        nodes.list().forEach(node -> node.startDkg(electionId, threshold(), attemptId));
    }

    /** No node is missing or working, and at least one does not have the key. */
    public static boolean canStart(List<NodeStatus<DkgStatus>> nodes) {
        return !isReady(nodes) && nodes.stream().noneMatch(
                node -> node.status() == DkgStatus.UNREACHABLE || node.status() == DkgStatus.RUNNING);
    }

    public static boolean isRunning(List<NodeStatus<DkgStatus>> nodes) {
        return nodes.stream().anyMatch(node -> node.status() == DkgStatus.RUNNING);
    }

    public static boolean isReady(List<NodeStatus<DkgStatus>> nodes) {
        return nodes.stream().allMatch(node -> node.status() == DkgStatus.COMPLETED);
    }

    /**
     * Reads the public keys from all the nodes and checks that they agree.
     *
     * @throws NodeException if a node is missing or the keys are different
     */
    public ElectionKeys keys(String electionId) {
        List<ScrutineerKey> scrutineers = new ArrayList<>();
        DkgPublicPayload first = null;
        for (ScrutineerNode node : nodes.list()) {
            ScrutineerNode.SignedKey key = node.publicKey(electionId);
            DkgPublicPayload payload = key.payload();
            requireExpected(payload, node, electionId);
            if (first == null) {
                first = payload;
            } else if (!first.electionKey().equals(payload.electionKey())) {
                throw new NodeException("Gli scrutatori 1 e " + node.index()
                        + " hanno chiavi diverse: la configurazione non viene pubblicata.");
            }
            scrutineers.add(key.toScrutineerKey());
        }
        ElectionKeys keys = new ElectionKeys(first.electionKey(), threshold(), scrutineers);
        if (!keys.areConsistent()) {
            throw new NodeException("Le chiavi degli scrutatori non corrispondono ai loro impegni: "
                    + "la configurazione non viene pubblicata.");
        }
        return keys;
    }

    /** The signature covers these fields: an answer of another election or node is not accepted. */
    private void requireExpected(DkgPublicPayload payload, ScrutineerNode node, String electionId) {
        if (!electionId.equals(payload.electionId())
                || payload.threshold() != threshold()
                || payload.scrutineerIndex() != node.index()
                || payload.electionKey() == null
                || payload.verificationKey() == null
                || payload.commitments() == null) {
            throw new NodeException("I dati dello scrutatore " + node.index() + " non riguardano questa elezione.");
        }
    }
}
