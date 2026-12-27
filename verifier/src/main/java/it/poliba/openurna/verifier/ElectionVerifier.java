package it.poliba.openurna.verifier;

import it.poliba.openurna.verifier.CheckResult.Outcome;

import java.io.PrintStream;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Runs all the checks on an election and prints a report. */
public final class ElectionVerifier {

    private final List<VerificationCheck> checks;

    private ElectionVerifier(VerificationCheck... entryChecks) {
        this.checks = Stream.concat(Stream.of(entryChecks), Stream.of(new PhaseCheck(), new TokenCheck(),
                new CountCheck(), new BallotCheck(), new DecryptionProofCheck(), new RecountCommand())).toList();
    }

    public static ElectionVerifier withSignatures(SigningKeys keys) {
        return new ElectionVerifier(ChainCheck.withSignatures(keys));
    }

    /** Only for the local tests without certificates: the verification is never complete. */
    public static ElectionVerifier insecure() {
        return new ElectionVerifier(ChainCheck.withoutSignatures(), new SkippedSignatures());
    }

    /**
     * @return FAILED if at least one check failed, otherwise NOT_EXECUTED if at least one was
     *         not executed: the verification is PASSED only if every check is
     */
    public Outcome verify(ElectionRecord election, PrintStream out) {
        out.println("Elezione " + election.electionId() + ": " + election.config().election().title());
        Set<Outcome> outcomes = EnumSet.noneOf(Outcome.class);
        for (VerificationCheck check : checks) {
            CheckResult result = run(check, election);
            out.printf("%-14s %s: %s%n", label(result.outcome()), check.name(), result.message());
            outcomes.add(result.outcome());
        }
        if (!election.seals().isEmpty()) {
            out.println("Impronta di chiusura, da confrontare con quella degli scrutatori: "
                    + election.seals().getFirst().hash());
        }
        if (outcomes.contains(Outcome.FAILED)) {
            return Outcome.FAILED;
        }
        return outcomes.contains(Outcome.NOT_EXECUTED) ? Outcome.NOT_EXECUTED : Outcome.PASSED;
    }

    /** The board is not trusted: strange data must not stop the other checks. */
    private static CheckResult run(VerificationCheck check, ElectionRecord election) {
        try {
            return check.run(election);
        } catch (VerificationStoppedException e) {
            throw e;
        } catch (RuntimeException e) {
            return CheckResult.failed("la bacheca contiene dati non validi");
        }
    }

    private static String label(Outcome outcome) {
        return switch (outcome) {
            case PASSED -> "[OK]";
            case FAILED -> "[ERRORE]";
            case NOT_EXECUTED -> "[NON ESEGUITO]";
        };
    }
}
