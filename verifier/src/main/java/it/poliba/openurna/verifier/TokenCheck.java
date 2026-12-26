package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.TokenSignature;
import it.poliba.openurna.verifier.ElectionRecord.Entry;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** Every vote has a token signed by the identity server, and no token is used twice (RF9, RNF3). */
public final class TokenCheck implements VerificationCheck {

    @Override
    public String name() {
        return "Gettoni";
    }

    @Override
    public CheckResult run(ElectionRecord election) {
        Set<String> used = new HashSet<>();
        for (Entry<VotePayload> vote : election.votes()) {
            if (!used.add(vote.payload().token().id())) {
                return CheckResult.failed("il gettone della voce " + vote.sequence() + " è già stato usato");
            }
        }
        byte[] tokenKey = election.config().tokenKey();
        Optional<Entry<VotePayload>> invalid = election.votes().parallelStream()
                .filter(vote -> !TokenSignature.isValid(vote.payload().token(), tokenKey))
                .findFirst();
        return invalid
                .map(vote -> CheckResult.failed("il gettone della voce " + vote.sequence() + " non è valido"))
                .orElseGet(() -> CheckResult.passed(used.size() + " gettoni validi e tutti diversi"));
    }
}
