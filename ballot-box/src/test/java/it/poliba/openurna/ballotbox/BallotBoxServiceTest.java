package it.poliba.openurna.ballotbox;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.ballotbox.storage.StoredElection;
import it.poliba.openurna.ballotbox.validation.RejectionReason;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.GroupParameters;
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

import java.math.BigInteger;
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
        elections.save(new StoredElection(SampleBallots.CONFIG,
                SampleBallots.TOKEN_KEY.getPublic().getEncoded(), ElectionPhase.OPEN));
    }

    private void assertRejected(RejectionReason reason, EncryptedBallot ballot, VotingToken token) {
        BallotRejectedException e = assertThrows(BallotRejectedException.class,
                () -> service.castBallot(ballot, token));
        assertEquals(reason, e.reason());
    }

    @Test
    void validBallotGetsAReceipt() {
        EncryptedBallot ballot = SampleBallots.ballot();

        assertEquals(new Receipt(ID, ballot.receiptHash()), service.castBallot(ballot, SampleBallots.token()));
    }

    @Test
    void sameBallotSentAgainGetsTheSameReceipt() {
        EncryptedBallot ballot = SampleBallots.ballot();
        VotingToken token = SampleBallots.token();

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
        service.castBallot(SampleBallots.ballot(), token);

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
    void ciphertextsMustBelongToTheGroup() {
        EncryptedBallot valid = SampleBallots.ballot();
        List<EncryptedSelection> selections = new ArrayList<>(valid.selections());
        BigInteger outside = GroupParameters.P.subtract(BigInteger.ONE);
        selections.set(0, SampleBallots.selection("lista-a", outside));

        assertRejected(RejectionReason.MALFORMED_BALLOT,
                new EncryptedBallot(ID, selections, valid.sumProof()), SampleBallots.token());
    }

    @Test
    void rejectionIsLoggedWithoutTheToken(CapturedOutput output) {
        VotingToken token = SampleBallots.token();
        service.castBallot(SampleBallots.ballot(), token);
        assertRejected(RejectionReason.TOKEN_ALREADY_USED, SampleBallots.ballot(), token);

        assertTrue(output.getAll().contains("Ballot rejected: TOKEN_ALREADY_USED"));
        assertFalse(output.getAll().contains(token.id()));
        assertFalse(output.getAll().contains(token.valueBase64()));
    }
}
