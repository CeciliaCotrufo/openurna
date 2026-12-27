package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.tally.ElectionResult;
import it.poliba.openurna.core.tally.HomomorphicTally;

import java.util.List;

/**
 * Repeats the tally from the public data and compares it with the published result
 * (RF9, RNF4). Context of the Strategy pattern: it runs the counting rule named in CONFIG,
 * with the same code of the official tally, and only the partial decryptions with a correct
 * proof (see {@link DecryptionProofCheck}).
 */
public final class RecountCommand implements VerificationCheck {

    @Override
    public String name() {
        return "Riconteggio";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        if (election.results().isEmpty()) {
            return CheckResult.notExecuted("il risultato non è ancora pubblicato");
        }
        if (election.seals().isEmpty()) {
            return CheckResult.failed("c'è un risultato ma manca la chiusura dell'urna");
        }
        List<PartialDecryptionPayload> decryptions = DecryptionProofCheck.validDecryptions(election);
        if (!DecryptionProofCheck.areEnough(decryptions.size(), election)) {
            return CheckResult.failed("le decifrature valide degli scrutatori non bastano");
        }
        List<EncryptedBallot> ballots = election.votes().stream().map(vote -> vote.payload().ballot()).toList();
        ElectionResult recount;
        try {
            recount = HomomorphicTally.count(election.config().election(), ballots, decryptions);
        } catch (IllegalArgumentException e) {
            return CheckResult.failed("i totali decifrati non corrispondono ai voti");
        }
        return recount.equals(election.results().getFirst().payload().result())
                ? CheckResult.passed("il risultato pubblicato coincide")
                : CheckResult.failed("il risultato pubblicato è diverso dal riconteggio");
    }
}
