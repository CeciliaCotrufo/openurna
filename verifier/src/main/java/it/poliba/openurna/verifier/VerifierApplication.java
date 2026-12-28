package it.poliba.openurna.verifier;

import it.poliba.openurna.verifier.CheckResult.Outcome;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Entry point of the public verification tool.
 * <p>
 * A command-line application that anyone can run, without credentials,
 * to verify an election using only public data from the bulletin board:
 * hash-chain integrity, token validity, absence of duplicate tokens,
 * consistency between issued ballots and recorded votes, and an
 * independent recount of the published results (RF9, RNF4).
 * <p>
 * Exit code: 0 if every check passes, 1 if a check fails, 2 if the verification cannot
 * start, 3 if no check fails but some of them were not executed.
 */
public final class VerifierApplication {

    private static final String INSECURE = "--insecure";
    private static final String INSECURE_WARNING = """

            *** ATTENZIONE: LE FIRME NON SONO STATE CONTROLLATE (--insecure) ***
            Questa verifica non dice chi ha scritto le voci: vale solo per le prove locali.""";

    private VerifierApplication() {
    }

    public static void main(String[] args) {
        // Accented letters are shown correctly also in Git Bash on Windows
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));
        System.exit(run(args));
    }

    static int run(String[] args) {
        boolean insecure = args.length == 2 && args[0].equals(INSECURE);
        if (args.length != 2 || (!insecure && args[0].startsWith("--"))) {
            System.err.println("Uso: java -jar verifier.jar <indirizzo-bacheca> <cartella-certificati>");
            System.err.println("Solo per le prove senza certificati: java -jar verifier.jar --insecure <indirizzo-bacheca>");
            return 2;
        }
        String address = insecure ? args[1] : args[0];
        try {
            SigningKeys keys = insecure ? null : new SigningKeys(Path.of(args[1]));
            ElectionVerifier verifier = insecure ? ElectionVerifier.insecure() : ElectionVerifier.withSignatures(keys);
            BoardReader board = insecure ? new BoardReader(address) : new BoardReader(address, keys.tls());
            Outcome outcome = verifier.verify(ElectionRecord.of(board.readAll()), System.out);
            System.out.println(switch (outcome) {
                case PASSED -> "Verifica riuscita: tutti i controlli sono corretti.";
                case FAILED -> "La verifica NON è riuscita.";
                case NOT_EXECUTED -> "Verifica INCOMPLETA: nessun errore, ma alcuni controlli non sono stati eseguiti.";
            });
            if (insecure) {
                System.out.println(INSECURE_WARNING);
            }
            return switch (outcome) {
                case PASSED -> 0;
                case FAILED -> 1;
                case NOT_EXECUTED -> 3;
            };
        } catch (VerificationStoppedException e) {
            System.err.println("Verifica interrotta: " + e.getMessage());
            return 2;
        } catch (IllegalArgumentException e) {
            System.err.println("L'indirizzo o la cartella non è valido");
            return 2;
        }
    }
}
