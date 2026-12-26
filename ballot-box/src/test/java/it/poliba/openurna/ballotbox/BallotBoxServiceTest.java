package it.poliba.openurna.ballotbox;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.ballotbox.storage.StoredElection;
import it.poliba.openurna.ballotbox.validation.RejectionReason;
import it.poliba.openurna.core.crypto.BallotEncryptor;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.ElectionPhase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.security.KeyPair;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Import(TestDatabase.class)
@ExtendWith(OutputCaptureExtension.class)
class BallotBoxServiceTest {

    private static final String ID = SampleBallots.CONFIG.electionId();

    @Autowired
    private BallotBoxService service;
    @Autowired
    private ElectionRepository elections;
    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void openElection() {
        jdbc.sql("TRUNCATE election CASCADE").update();
        elections.save(SampleBallots.election(ElectionPhase.OPEN));
    }

    private void assertRejected(RejectionReason reason, EncryptedBallot ballot, VotingToken token) {
        BallotRejectedException e = assertThrows(BallotRejectedException.class,
                () -> service.castBallot(ballot, token));
        assertEquals(reason, e.reason());
    }

    @Test
    void validBallotGetsAReceipt() {
        VotingToken token = SampleBallots.token();
        EncryptedBallot ballot = SampleBallots.validBallot(token);

        assertEquals(new Receipt(ID, ballot.receiptHash(), null, null), service.castBallot(ballot, token));
    }

    @Test
    void sameBallotSentAgainGetsTheSameReceipt() {
        VotingToken token = SampleBallots.token();
        EncryptedBallot ballot = SampleBallots.validBallot(token);

        assertEquals(service.castBallot(ballot, token), service.castBallot(ballot, token));
    }

    @Test
    void electionMustBeOpen() {
        EncryptedBallot unknown = SampleBallots.ballot("other", List.of("lista-a", "BLANK"));
        assertRejected(RejectionReason.ELECTION_NOT_OPEN, unknown, SampleBallots.token());

        elections.advancePhase(ID, ElectionPhase.CLOSED);
        assertRejected(RejectionReason.ELECTION_NOT_OPEN, SampleBallots.ballot(), SampleBallots.token());
    }

    @Test
    void forgedTokensAreRefused() {
        KeyPair otherElection = SampleBallots.newKey();
        assertRejected(RejectionReason.INVALID_TOKEN, SampleBallots.ballot(), SampleBallots.token(otherElection));

        byte[] outOfRange = new byte[VotingToken.SIGNATURE_BYTES];
        Arrays.fill(outOfRange, (byte) 0xFF);
        VotingToken forged = new VotingToken(SampleBallots.token().value(), outOfRange);
        assertRejected(RejectionReason.INVALID_TOKEN, SampleBallots.ballot(), forged);
    }

    @Test
    void usedTokenIsRefused() {
        VotingToken token = SampleBallots.token();
        service.castBallot(SampleBallots.validBallot(token), token);

        assertRejected(RejectionReason.TOKEN_ALREADY_USED, SampleBallots.ballot(), token);
    }

    @Test
    void optionsMustMatchTheElection() {
        List<String> missing = List.of("lista-a", "lista-a:rossi", "BLANK");
        List<String> wrongOrder = List.of("lista-b", "lista-a", "lista-a:rossi", "BLANK");

        assertRejected(RejectionReason.MALFORMED_BALLOT, SampleBallots.ballot(ID, missing), SampleBallots.token());
        assertRejected(RejectionReason.MALFORMED_BALLOT, SampleBallots.ballot(ID, wrongOrder), SampleBallots.token());
    }

    @Test
    void withoutTheElectionKeyNobodyCanVote() {
        jdbc.sql("TRUNCATE election CASCADE").update();
        elections.save(new StoredElection(SampleBallots.CONFIG,
                SampleBallots.TOKEN_KEY.getPublic().getEncoded(), null, ElectionPhase.OPEN));
        VotingToken token = SampleBallots.token();

        assertRejected(RejectionReason.ELECTION_NOT_OPEN, SampleBallots.validBallot(token), token);
    }

    @Test
    void proofsMustBeValid() {
        assertRejected(RejectionReason.MALFORMED_BALLOT, SampleBallots.ballot(), SampleBallots.token());
    }

    /** A ballot is public on the board: nobody can send it again as their own vote. */
    @Test
    void copiedBallotIsRefused() {
        EncryptedBallot copied = SampleBallots.validBallot(SampleBallots.token());

        assertRejected(RejectionReason.MALFORMED_BALLOT, copied, SampleBallots.token());
    }

    /** Each option has a valid 0/1 proof, but two of them are chosen. */
    @Test
    void doubleVoteIsRefusedAndTheTokenStaysValid() {
        VotingToken token = SampleBallots.token();
        EncryptedBallot valid = SampleBallots.validBallot(token);
        List<EncryptedSelection> selections = new ArrayList<>(valid.selections());
        selections.set(0, new BallotEncryptor(ID, SampleBallots.OPTIONS, SampleBallots.ELECTION_KEY)
                .encrypt("lista-a", token.value()).selections().getFirst());

        assertRejected(RejectionReason.MALFORMED_BALLOT,
                new EncryptedBallot(ID, selections, valid.sumProof()), token);
        assertEquals(valid.receiptHash(), service.castBallot(valid, token).ballotHash());
    }

    @Test
    void rejectionIsLoggedWithoutTheToken(CapturedOutput output) {
        VotingToken token = SampleBallots.token();
        service.castBallot(SampleBallots.validBallot(token), token);
        assertRejected(RejectionReason.TOKEN_ALREADY_USED, SampleBallots.ballot(), token);

        assertTrue(output.getAll().contains("Ballot rejected: TOKEN_ALREADY_USED"));
        assertFalse(output.getAll().contains(token.id()));
        assertFalse(output.getAll().contains(token.valueBase64()));
    }
}
