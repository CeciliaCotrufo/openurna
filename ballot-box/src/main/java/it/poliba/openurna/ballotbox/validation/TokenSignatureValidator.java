package it.poliba.openurna.ballotbox.validation;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.core.crypto.VotingToken;
import org.bouncycastle.crypto.CipherParameters;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.engines.RSAEngine;
import org.bouncycastle.crypto.signers.PSSSigner;
import org.bouncycastle.crypto.util.PublicKeyFactory;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Second check: the token was signed by the identity server for this election
 * (RFC 9474, RSABSSA-SHA384-PSS-Deterministic). Every election has its own key, so
 * a token of another election is refused.
 */
public class TokenSignatureValidator extends BallotValidator {

    private static final int SALT_BYTES = 48;

    private final ElectionRepository elections;

    public TokenSignatureValidator(ElectionRepository elections) {
        super(RejectionReason.INVALID_TOKEN);
        this.elections = elections;
    }

    @Override
    protected boolean check(BallotSubmission submission) {
        return elections.find(submission.electionId())
                .filter(election -> isSigned(submission.token(), election.tokenKey()))
                .isPresent();
    }

    private static boolean isSigned(VotingToken token, byte[] tokenKey) {
        PSSSigner verifier = new PSSSigner(new RSAEngine(), new SHA384Digest(), SALT_BYTES);
        verifier.init(false, publicKey(tokenKey));
        verifier.update(token.value(), 0, VotingToken.VALUE_BYTES);
        return verifier.verifySignature(token.signature());
    }

    private static CipherParameters publicKey(byte[] encoded) {
        try {
            return PublicKeyFactory.createKey(encoded);
        } catch (IOException e) {
            throw new UncheckedIOException("Invalid token key in ballot-db", e);
        }
    }
}
