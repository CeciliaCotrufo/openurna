package it.poliba.openurna.commission.tally;

import it.poliba.openurna.commission.nodes.DecryptionStatus;
import it.poliba.openurna.commission.nodes.NodeStatus;
import it.poliba.openurna.commission.nodes.TallyNodes;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.tally.ElectionResult;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static it.poliba.openurna.commission.tally.SampleTally.ELECTION;
import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static it.poliba.openurna.core.crypto.GroupParameters.P;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TallyServiceTest {

    private final FakeBoard board = new FakeBoard();
    private final SampleTally sample = new SampleTally(board);
    private final TallyNodes nodes = mock(TallyNodes.class);
    private final TallyService service = new TallyService(board, nodes, (partial, key, totals) -> true);

    private void assertProblem(String message, TallyService tally) {
        String actual = assertThrows(TallyException.class, () -> tally.count(ELECTION)).getMessage();
        assertTrue(actual.contains(message), actual);
    }

    @Test
    void twoScrutineersAreEnough() {
        sample.voteAndSeal(4);
        sample.decrypt(1);
        assertFalse(service.canCount(ELECTION));
        assertProblem("almeno 2 scrutatori", service);

        sample.decrypt(3);
        assertTrue(service.canCount(ELECTION));
        ElectionResult result = service.count(ELECTION);

        assertEquals(Map.of("lista-1", 2, "lista-2", 1), result.votesByList());
        assertEquals(Map.of("lista-1:candidato-1", 2), result.votesByCandidate());
        assertEquals(1, result.blankVotes());
        assertEquals(List.of("lista-1:candidato-1"), result.electedCandidates());

        sample.decrypt(2);
        assertEquals(result, service.count(ELECTION));
    }

    @Test
    void onlyTheRightDecryptionsAreUsed() {
        sample.voteAndSeal(4);
        sample.decrypt(1);
        sample.decrypt(2, "scrutineer-3", sample.sealHash(), SampleTally.share(2));
        sample.decrypt(2, "scrutineer-2", "another-board", SampleTally.share(2));
        sample.decrypt(4, "scrutineer-4", sample.sealHash(), SampleTally.share(4));
        sample.decrypt(1);

        assertFalse(service.canCount(ELECTION));
        assertProblem("almeno 2 scrutatori", service);
    }

    @Test
    void wrongDecryptionDoesNotGiveAResult() {
        sample.voteAndSeal(4);
        sample.decrypt(1);
        sample.decrypt(2, "scrutineer-2", sample.sealHash(), BigInteger.TWO);

        assertProblem("non si possono decifrare", service);
    }

    @Test
    void decryptionWithAWrongProofIsLeftOut() {
        sample.voteAndSeal(4);
        sample.decrypt(1, 3);
        sample.decrypt(2, "scrutineer-2", sample.sealHash(), BigInteger.TWO);
        TallyService checking = new TallyService(board, nodes,
                (partial, key, totals) -> key.equals(G.modPow(SampleTally.share(1), P)) || key.equals(G.modPow(SampleTally.share(3), P)));

        assertEquals(1, checking.count(ELECTION).blankVotes());
    }

    @Test
    void missingVotesAreFound() {
        sample.voteAndSeal(5);
        sample.decrypt(1, 2);

        assertProblem("ci sono 4 voti, ma l'urna ne ha dichiarati 5", service);
    }

    /** The check of the proofs needs a total for every option, also when nobody voted. */
    @Test
    void electionWithoutVotesHasAResult() {
        sample.voteAndSeal(0, new BallotOption[0]);
        sample.decrypt(1, 2);
        TallyService checking = new TallyService(board, nodes, (partial, key, totals) ->
                partial.shares().stream().allMatch(share -> totals.containsKey(share.optionId())));

        ElectionResult result = checking.count(ELECTION);

        assertEquals(0, result.blankVotes());
        assertEquals(List.of(), result.electedCandidates());
    }

    @Test
    void theBoardSaysWhoPublished() {
        sample.voteAndSeal(4);
        sample.decrypt(3);
        when(nodes.decryptionStatus(ELECTION)).thenReturn(List.of(
                new NodeStatus<>(1, DecryptionStatus.WAITING_CONFIRMATION),
                new NodeStatus<>(2, DecryptionStatus.UNREACHABLE),
                new NodeStatus<>(3, DecryptionStatus.UNREACHABLE)));

        assertEquals(List.of(DecryptionStatus.WAITING_CONFIRMATION, DecryptionStatus.UNREACHABLE,
                DecryptionStatus.PUBLISHED), service.decryptionStatus(ELECTION).stream().map(NodeStatus::status).toList());
    }

    @Test
    void withoutTheSealThereIsNoTally() {
        assertTrue(service.sealStatus(ELECTION).isEmpty());
        assertThrows(TallyException.class, () -> service.confirmations(ELECTION));
        assertThrows(TallyException.class, () -> service.count(ELECTION));
    }
}
