package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.SampleBallots;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BallotValidatorTest {

    private final List<RejectionReason> executed = new ArrayList<>();

    private BallotValidator validator(RejectionReason reason, boolean passes) {
        return new BallotValidator(reason) {
            @Override
            protected boolean check(BallotSubmission submission) {
                executed.add(reason);
                return passes;
            }
        };
    }

    @Test
    void ballotIsValidWhenEveryCheckPasses() {
        BallotValidator first = validator(RejectionReason.ELECTION_NOT_OPEN, true);
        first.setNext(validator(RejectionReason.INVALID_TOKEN, true))
                .setNext(validator(RejectionReason.MALFORMED_BALLOT, true));

        assertTrue(first.validate(SampleBallots.submission()).isValid());
        assertEquals(List.of(RejectionReason.ELECTION_NOT_OPEN, RejectionReason.INVALID_TOKEN,
                RejectionReason.MALFORMED_BALLOT), executed);
    }

    @Test
    void firstFailedCheckStopsTheChain() {
        BallotValidator first = validator(RejectionReason.ELECTION_NOT_OPEN, true);
        first.setNext(validator(RejectionReason.INVALID_TOKEN, false))
                .setNext(validator(RejectionReason.MALFORMED_BALLOT, true));

        assertEquals(RejectionReason.INVALID_TOKEN, first.validate(SampleBallots.submission()).reason());
        assertEquals(List.of(RejectionReason.ELECTION_NOT_OPEN, RejectionReason.INVALID_TOKEN), executed);
    }
}
