package it.poliba.openurna.core.election;

import it.poliba.openurna.core.crypto.BinaryProof;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.SumProof;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigInteger;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ElectionTest {

    private static final ElectionConfig CONFIG = ElectionConfigTest.sampleConfig();
    private static final SealConfirmations CONFIRMED = new SealConfirmations(2, 2, 0);

    private static final Map<String, Consumer<Election>> OPERATIONS = Map.of(
            "configure", election -> election.configure(CONFIG),
            "open", Election::open,
            "castBallot", election -> election.castBallot(ballot()),
            "close", Election::close,
            "startTally", election -> election.startTally(CONFIRMED),
            "publishResults", Election::publishResults);

    @Test
    void electionGoesThroughAllThePhases() {
        Election election = new Election();
        assertEquals(ElectionPhase.CONFIGURING, election.phase());

        election.configure(CONFIG);
        assertEquals(ElectionPhase.CONFIGURING, election.phase());
        assertEquals(CONFIG, election.config());

        election.open();
        assertEquals(ElectionPhase.OPEN, election.phase());
        election.close();
        assertEquals(ElectionPhase.CLOSED, election.phase());
        election.startTally(CONFIRMED);
        assertEquals(ElectionPhase.TALLYING, election.phase());
        election.publishResults();
        assertEquals(ElectionPhase.PUBLISHED, election.phase());
    }

    @ParameterizedTest
    @CsvSource({
            "CONFIGURING, configure open",
            "OPEN,        castBallot close",
            "CLOSED,      startTally",
            "TALLYING,    publishResults",
            "PUBLISHED,   ''"
    })
    void onlyTheOperationsOfThePhaseAreAllowed(ElectionPhase phase, String allowed) {
        OPERATIONS.forEach((name, operation) -> {
            Election election = Election.restore(CONFIG, phase);
            if (allowed.contains(name)) {
                assertDoesNotThrow(() -> operation.accept(election), name);
            } else {
                assertThrows(IllegalPhaseException.class, () -> operation.accept(election), name);
                assertEquals(phase, election.phase());
            }
        });
    }

    @ParameterizedTest
    @EnumSource(ElectionPhase.class)
    void electionIsRebuiltFromItsPhase(ElectionPhase phase) {
        Election election = Election.restore(CONFIG, phase);

        assertEquals(phase, election.phase());
        assertEquals(CONFIG, election.config());
    }

    @Test
    void castingABallotDoesNotChangeThePhase() {
        Election election = Election.restore(CONFIG, ElectionPhase.OPEN);

        election.castBallot(ballot());
        election.castBallot(ballot());

        assertEquals(ElectionPhase.OPEN, election.phase());
    }

    @Test
    void electionWithoutConfigurationCannotOpen() {
        Election election = new Election();

        assertThrows(IllegalStateException.class, election::open);
        assertEquals(ElectionPhase.CONFIGURING, election.phase());
    }

    @ParameterizedTest
    @CsvSource({
            "2, 0, true",
            "3, 0, true",
            "1, 0, false",
            "2, 1, false"
    })
    void tallyNeedsEnoughConfirmationsAndNoConflict(int matching, int conflicting, boolean starts) {
        Election election = Election.restore(CONFIG, ElectionPhase.CLOSED);
        SealConfirmations confirmations = new SealConfirmations(2, matching, conflicting);

        if (starts) {
            election.startTally(confirmations);
            assertEquals(ElectionPhase.TALLYING, election.phase());
        } else {
            assertThrows(IllegalStateException.class, () -> election.startTally(confirmations));
            assertEquals(ElectionPhase.CLOSED, election.phase());
        }
    }

    /** A ballot with the right format; its proofs are checked by the ballot box, not here. */
    private static EncryptedBallot ballot() {
        BigInteger one = BigInteger.ONE;
        return new EncryptedBallot(CONFIG.electionId(), CONFIG.options().stream()
                .map(option -> new EncryptedSelection(option.id(),
                        new ElGamalCiphertext(one, one), new BinaryProof(one, one, one, one)))
                .toList(), new SumProof(one, one));
    }
}
