package it.poliba.openurna.commission.nodes;

import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyGenerationServiceTest {

    private static final String ELECTION = "demo-2026";

    private FakeNodes nodes;
    private KeyGenerationService service;

    @BeforeEach
    void startNodes() throws Exception {
        nodes = new FakeNodes();
        service = new KeyGenerationService(NodesConfig.connect(nodes.addresses(), ""));
    }

    @AfterEach
    void stopNodes() {
        nodes.close();
    }

    private void assertProblem(String message, Runnable operation) {
        String actual = assertThrows(NodeException.class, operation::run).getMessage();
        assertTrue(actual.contains(message), actual);
    }

    @Test
    void allTheNodesStartTheSameAttempt() {
        service.start(ELECTION);

        String request = nodes.started.getFirst();
        assertTrue(request.matches(
                "\\{\"electionId\":\"demo-2026\",\"threshold\":2,\"attemptId\":\"[0-9a-f-]{36}\"}"), request);
        assertEquals(Collections.nCopies(3, request), nodes.started);
    }

    @Test
    void nothingStartsIfANodeIsMissingOrWorking() {
        nodes.status[1] = "RUNNING";
        assertProblem("non può partire", () -> service.start(ELECTION));
        assertTrue(KeyGenerationService.isRunning(service.status(ELECTION)));

        nodes.status[1] = "NOT_STARTED";
        nodes.stop(2);
        assertProblem("non può partire", () -> service.start(ELECTION));
        assertEquals(List.of(DkgStatus.NOT_STARTED, DkgStatus.NOT_STARTED, DkgStatus.UNREACHABLE),
                service.status(ELECTION).stream().map(NodeStatus::status).toList());
        assertTrue(nodes.started.isEmpty());
    }

    @Test
    void afterAFailureItCanStartAgain() {
        nodes.status[0] = "FAILED";
        nodes.status[1] = "COMPLETED";

        service.start(ELECTION);

        assertEquals(3, nodes.started.size());
        service.start(ELECTION);
        assertNotEquals(nodes.started.get(0), nodes.started.get(3));
        nodes.startAnswer = 409;
        assertProblem("ha già una chiave definitiva", () -> service.start(ELECTION));
    }

    @Test
    void equalKeysAreAccepted() {
        nodes.allCompleted();

        ElectionKeys keys = service.keys(ELECTION);

        assertEquals(FakeNodes.power(65), keys.electionKey());
        assertEquals(2, keys.threshold());
        assertEquals(List.of(1, 2, 3), keys.scrutineers().stream().map(ScrutineerKey::index).toList());
        assertFalse(KeyGenerationService.canStart(service.status(ELECTION)));
    }

    @Test
    void withoutAllTheKeysNothingIsReturned() {
        nodes.allCompleted();
        nodes.status[2] = "RUNNING";

        assertProblem("Lo scrutatore 3 non ha ancora la chiave", () -> service.keys(ELECTION));
        assertFalse(KeyGenerationService.isReady(service.status(ELECTION)));
    }

    @Test
    void differentKeysAreRefused() {
        nodes.allCompleted();
        nodes.keys[1] = FakeNodes.key(2, ELECTION, FakeNodes.power(66));

        assertProblem("Gli scrutatori 1 e 2 hanno chiavi diverse", () -> service.keys(ELECTION));
    }

    /** All the nodes say the same key, but it is not the one of their commitments. */
    @Test
    void keysMustMatchTheCommitments() {
        nodes.allCompleted();
        for (int i = 0; i < 3; i++) {
            nodes.keys[i] = FakeNodes.key(i + 1, ELECTION, FakeNodes.power(66));
        }

        assertProblem("non corrispondono ai loro impegni", () -> service.keys(ELECTION));
    }

    @Test
    void answersOfAnotherElectionOrNodeAreRefused() {
        nodes.allCompleted();
        DkgPublicPayload right = nodes.keys[1];
        for (DkgPublicPayload wrong : List.of(
                FakeNodes.key(2, "other", right.electionKey()),
                FakeNodes.key(3, ELECTION, right.electionKey()),
                new DkgPublicPayload(ELECTION, 1, 2, right.electionKey(), right.verificationKey(), right.commitments()),
                new DkgPublicPayload(ELECTION, 2, 2, right.electionKey(), right.verificationKey(), null))) {
            nodes.keys[1] = wrong;
            assertProblem("non riguardano questa elezione", () -> service.keys(ELECTION));
        }
    }
}
