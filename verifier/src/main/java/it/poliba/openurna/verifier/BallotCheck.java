package it.poliba.openurna.verifier;

import it.poliba.openurna.core.CryptoContext;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.BallotVerifier;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.verifier.ElectionRecord.Entry;

import java.util.List;
import java.util.Optional;

/**
 * Every encrypted ballot contains exactly one choice, proved without decrypting it (RF9, RNF1).
 * It is the slowest check, so the ballots are checked in parallel (RNF4).
 */
public final class BallotCheck implements VerificationCheck {

    @Override
    public String name() {
        return "Voti cifrati";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        if (election.config().electionKey() == null) {
            return CheckResult.failed("nella configurazione manca la chiave dell'elezione");
        }
        CryptoContext crypto = CryptoContext.getInstance();
        List<String> options = election.config().election().options().stream().map(BallotOption::id).toList();
        Optional<Entry<VotePayload>> invalid = election.votes().parallelStream()
                .filter(vote -> !BallotVerifier.isValid(vote.payload().ballot(), election.electionId(),
                        vote.payload().token().value(), options,
                        crypto.keysOf(election.config()).electionPublicKey()))
                .findFirst();
        return invalid
                .map(vote -> CheckResult.failed("il voto della voce " + vote.sequence() + " non è valido"))
                .orElseGet(() -> CheckResult.passed(election.votes().size() + " voti con una sola scelta ciascuno"));
    }
}
