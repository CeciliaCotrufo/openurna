package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.tally.ElectionResult;
import it.poliba.openurna.core.tally.HomomorphicTally;
import it.poliba.openurna.verifier.ElectionRecord.Entry;

import java.util.List;

/**
 * Repeats the tally from the public data and compares it with the published result
 * (RF9, RNF4). Context of the Strategy pattern: it runs the counting rule named in CONFIG,
 * with the same code of the official tally. It relies on the partial decryptions, whose
 * proofs are the job of {@link DecryptionProofCheck}.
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
        String sealHash = election.seals().getFirst().hash();
        List<Entry<PartialDecryptionPayload>> published = election.partialDecryptions();
        if (!published.stream().allMatch(RecountCommand::isFromItsScrutineer)) {
            return CheckResult.failed("una decifratura non è dello scrutatore che l'ha pubblicata");
        }
        List<PartialDecryptionPayload> partials = published.stream().map(Entry::payload).toList();
        if (!partials.stream().allMatch(partial -> sealHash.equals(partial.sealHash()))) {
            return CheckResult.failed("uno scrutatore ha decifrato una bacheca diversa da questa");
        }
        Integer threshold = election.config().threshold();
        if (threshold == null || partials.size() < threshold) {
            return CheckResult.failed("le decifrature degli scrutatori non bastano");
        }
        List<EncryptedBallot> ballots = election.votes().stream().map(vote -> vote.payload().ballot()).toList();
        ElectionResult recount;
        try {
            recount = HomomorphicTally.count(election.config().election(), ballots, partials);
        } catch (IllegalArgumentException e) {
            return CheckResult.failed("i voti non si possono ricontare: una decifratura è sbagliata");
        }
        return recount.equals(election.results().getFirst().payload().result())
                ? CheckResult.passed("il risultato pubblicato coincide")
                : CheckResult.failed("il risultato pubblicato è diverso dal riconteggio");
    }

    private static boolean isFromItsScrutineer(Entry<PartialDecryptionPayload> entry) {
        return entry.sender().equals("scrutineer-" + entry.payload().scrutineerIndex());
    }
}
