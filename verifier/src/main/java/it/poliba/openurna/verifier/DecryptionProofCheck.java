package it.poliba.openurna.verifier;

/**
 * Proofs of the partial decryptions (RF9, RF11): each scrutineer used its own share of the key.
 * To be done with {@code PartialDecryptionVerifier} when it is in openurna-core: until then it is
 * always reported as not executed.
 */
public final class DecryptionProofCheck implements VerificationCheck {

    @Override
    public String name() {
        return "Prove degli scrutatori";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        return CheckResult.notExecuted("la verifica delle decifrature parziali non è ancora disponibile");
    }
}
