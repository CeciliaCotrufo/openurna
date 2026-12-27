package it.poliba.openurna.verifier;

import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.verifier.ElectionRecord.Entry;

import java.util.Arrays;
import java.util.List;

/** The election went through its phases in order, and every entry belongs to the right one (RF10, RF11). */
public final class PhaseCheck implements VerificationCheck {

    @Override
    public String name() {
        return "Fasi dell'elezione";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        List<ElectionPhase> phases = election.phaseChanges().stream().map(entry -> entry.payload().phase()).toList();
        List<ElectionPhase> order = Arrays.asList(ElectionPhase.values()).subList(1, ElectionPhase.values().length);
        if (phases.size() > order.size() || !phases.equals(order.subList(0, phases.size()))) {
            return CheckResult.failed("le fasi non sono nell'ordine giusto: " + phases);
        }
        if (election.configs().size() != 1) {
            return CheckResult.failed("la configurazione è stata pubblicata più di una volta");
        }
        if (election.seals().size() > 1 || election.results().size() > 1) {
            return CheckResult.failed("la chiusura o il risultato sono stati pubblicati più di una volta");
        }

        long configured = election.configs().getFirst().sequence();
        long opened = positionOf(ElectionPhase.OPEN, election);
        long sealed = election.seals().isEmpty() ? Long.MAX_VALUE : election.seals().getFirst().sequence();
        long tallying = positionOf(ElectionPhase.TALLYING, election);
        if (configured > opened || !allBetween(election.votes(), opened, sealed)) {
            return CheckResult.failed("ci sono voti pubblicati prima dell'apertura o dopo la chiusura");
        }
        if (!allBetween(election.seals(), positionOf(ElectionPhase.CLOSED, election), tallying)
                || !allBetween(election.partialDecryptions(), tallying, Long.MAX_VALUE)
                || !allBetween(election.results(), tallying, Long.MAX_VALUE)) {
            return CheckResult.failed("chiusura, scrutinio o risultato sono stati pubblicati nella fase sbagliata");
        }
        return CheckResult.passed("fase attuale: " + (phases.isEmpty() ? ElectionPhase.CONFIGURING : phases.getLast()));
    }

    /** Returns the largest number if the phase has not been reached. */
    private static long positionOf(ElectionPhase phase, ElectionRecord election) {
        return election.phaseChanges().stream()
                .filter(entry -> entry.payload().phase() == phase)
                .mapToLong(Entry::sequence)
                .findFirst()
                .orElse(Long.MAX_VALUE);
    }

    private static <T> boolean allBetween(List<Entry<T>> entries, long after, long before) {
        return entries.stream().allMatch(entry -> entry.sequence() > after && entry.sequence() < before);
    }
}
