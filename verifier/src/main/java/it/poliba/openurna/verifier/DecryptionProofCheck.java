package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.PartialDecryptionVerifier;
import it.poliba.openurna.core.tally.HomomorphicTally;
import it.poliba.openurna.verifier.ElectionRecord.Entry;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Proofs of the partial decryptions (RF9, RF11): each scrutineer used its own share of the key
 * on the totals of this board. As in the official tally, a wrong decryption is left out and
 * does not stop the election, if the other ones are enough.
 */
public final class DecryptionProofCheck implements VerificationCheck {

    @Override
    public String name() {
        return "Prove degli scrutatori";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        List<Entry<PartialDecryptionPayload>> published = election.partialDecryptions();
        if (published.isEmpty()) {
            return CheckResult.notExecuted("nessuno scrutatore ha ancora decifrato i totali");
        }
        if (!published.stream().allMatch(DecryptionProofCheck::isFromItsScrutineer)) {
            return CheckResult.failed("una decifratura non è dello scrutatore che l'ha pubblicata");
        }
        if (election.seals().isEmpty() || !published.stream().allMatch(
                entry -> election.seals().getFirst().hash().equals(entry.payload().sealHash()))) {
            return CheckResult.failed("uno scrutatore ha decifrato una bacheca diversa da questa");
        }
        int valid = validDecryptions(election).size();
        int wrong = (int) published.stream().map(entry -> entry.payload().scrutineerIndex()).distinct().count() - valid;
        String message = valid + " decifrature valide, " + wrong + " sbagliate";
        if (areEnough(valid, election)) {
            return CheckResult.passed(message);
        }
        return wrong == 0 && election.results().isEmpty()
                ? CheckResult.notExecuted("lo scrutinio non è finito: " + message)
                : CheckResult.failed("le decifrature valide non bastano: " + message);
    }

    static boolean areEnough(int decryptions, ElectionRecord election) {
        Integer threshold = election.config().threshold();
        return threshold != null && decryptions >= threshold;
    }

    /** One partial decryption with a correct proof for each scrutineer: only these are used for the recount. */
    static List<PartialDecryptionPayload> validDecryptions(ElectionRecord election) {
        List<ScrutineerKey> scrutineers = election.config().scrutineers();
        List<EncryptedBallot> ballots = election.votes().stream().map(vote -> vote.payload().ballot()).toList();
        Map<String, ElGamalCiphertext> totals =
                HomomorphicTally.encryptedTotals(election.config().election(), ballots);
        Map<Integer, PartialDecryptionPayload> valid = new TreeMap<>();
        election.partialDecryptions().stream()
                .map(Entry::payload)
                .filter(partial -> partial.scrutineerIndex() <= scrutineers.size()
                        && PartialDecryptionVerifier.isValid(partial,
                        scrutineers.get(partial.scrutineerIndex() - 1).verificationKey(), totals))
                .forEach(partial -> valid.putIfAbsent(partial.scrutineerIndex(), partial));
        return List.copyOf(valid.values());
    }

    private static boolean isFromItsScrutineer(Entry<PartialDecryptionPayload> entry) {
        return entry.sender().equals("scrutineer-" + entry.payload().scrutineerIndex());
    }
}
