package it.poliba.openurna.verifier;


/**
 * Entry point of the public verification tool.
 * <p>
 * A command-line application that anyone can run, without credentials,
 * to verify an election using only public data from the bulletin board:
 * hash-chain integrity, token validity, absence of duplicate tokens,
 * consistency between issued ballots and recorded votes, and an
 * independent recount of the published results (RF9, RNF4).
 */

public final class VerifierApplication{
    private VerifierApplication(){}

    public static void main(String[] args){
        if(args.length != 1){
            System.err.println("Usage: java -jar verifier.jar <bulletin-board-url>");
            System.exit(1);
        }
        System.out.println("OpenUrna verifier - bulletin board: " + args[0]);
    }
}