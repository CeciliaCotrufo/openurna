package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.verifier.ElectionRecord.Entry;

import java.util.List;

/** The votes are not more than the issued tokens, and are as many as declared at the closing (RF9, RF10). */
public final class CountCheck implements VerificationCheck {

    @Override
    public String name() {
        return "Numero dei voti";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        int votes = election.votes().size();
        List<Entry<IssuedCountPayload>> counts = election.issuedCounts();
        int issued = counts.isEmpty() ? 0 : counts.getLast().payload().count();
        for (int i = 1; i < counts.size(); i++) {
            if (counts.get(i).payload().count() < counts.get(i - 1).payload().count()) {
                return CheckResult.failed("il numero dei gettoni rilasciati è diminuito alla voce "
                        + counts.get(i).sequence());
            }
        }
        if (votes > issued) {
            return CheckResult.failed("%d voti ma solo %d gettoni rilasciati".formatted(votes, issued));
        }
        if (election.seals().isEmpty()) {
            return CheckResult.passed("%d voti finora, %d gettoni rilasciati".formatted(votes, issued));
        }
        if (counts.isEmpty() || !counts.getLast().payload().finalCount()) {
            return CheckResult.failed("manca il numero finale dei gettoni rilasciati");
        }
        int declared = election.seals().getFirst().payload().voteCount();
        if (declared != votes) {
            return CheckResult.failed("alla chiusura erano dichiarati %d voti, ma sono %d".formatted(declared, votes));
        }
        return CheckResult.passed("%d voti, %d gettoni rilasciati".formatted(votes, issued));
    }
}
