package it.poliba.openurna.ballotbox;

import it.poliba.openurna.ballotbox.storage.BallotRepository;
import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.ballotbox.validation.BallotSubmission;
import it.poliba.openurna.ballotbox.validation.BallotValidator;
import it.poliba.openurna.ballotbox.validation.CiphertextFormatValidator;
import it.poliba.openurna.ballotbox.validation.ElectionOpenValidator;
import it.poliba.openurna.ballotbox.validation.RejectionReason;
import it.poliba.openurna.ballotbox.validation.TokenNotSpentValidator;
import it.poliba.openurna.ballotbox.validation.TokenSignatureValidator;
import it.poliba.openurna.ballotbox.validation.ValidationResult;
import it.poliba.openurna.core.CryptoContext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.IllegalPhaseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Receives the votes (RF5): Client role of the Chain of Responsibility pattern.
 * Builds the chain once, from the fastest check to the slowest, and saves only the
 * ballots that pass all the checks.
 */
@Service
public class BallotBoxService {

    private static final Logger LOG = LoggerFactory.getLogger(BallotBoxService.class);

    private final BallotValidator firstValidator;
    private final BallotRepository ballots;
    private final ReceiptSigner signer;

    public BallotBoxService(ElectionRepository elections, BallotRepository ballots, ReceiptSigner signer,
                            CryptoContext crypto) {
        this.ballots = ballots;
        this.signer = signer;
        this.firstValidator = new ElectionOpenValidator(elections);
        firstValidator.setNext(new TokenSignatureValidator(elections, crypto))
                .setNext(new TokenNotSpentValidator(ballots))
                .setNext(new CiphertextFormatValidator(elections, crypto));
    }

    /**
     * Validates and saves a ballot. The receipt is returned only after the ballot is
     * permanently stored (RNF5).
     *
     * @throws BallotRejectedException if the ballot is not accepted
     */
    public Receipt castBallot(EncryptedBallot ballot, VotingToken token) {
        ValidationResult result = firstValidator.validate(new BallotSubmission(ballot, token));
        if (!result.isValid()) {
            throw rejected(result.reason());
        }
        try {
            if (!ballots.save(ballot, token)) {
                throw rejected(RejectionReason.TOKEN_ALREADY_USED);
            }
        } catch (IllegalPhaseException e) {
            throw rejected(RejectionReason.ELECTION_NOT_OPEN);
        }
        return signer.receipt(ballot.electionId(), ballot.receiptHash());
    }

    /** Logs only the reason, never the token or the ballot (RNF1). */
    private static BallotRejectedException rejected(RejectionReason reason) {
        LOG.info("Ballot rejected: {}", reason);
        return new BallotRejectedException(reason);
    }
}
