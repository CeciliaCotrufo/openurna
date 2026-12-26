package it.poliba.openurna.ballotbox;

import it.poliba.openurna.ballotbox.storage.StoredElection;
import it.poliba.openurna.ballotbox.validation.BallotSubmission;
import it.poliba.openurna.core.crypto.BallotEncryptor;
import it.poliba.openurna.core.crypto.BinaryProof;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.GroupParameters;
import it.poliba.openurna.core.crypto.SumProof;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import org.bouncycastle.crypto.CryptoException;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.engines.RSAEngine;
import org.bouncycastle.crypto.signers.PSSSigner;
import org.bouncycastle.crypto.util.PrivateKeyFactory;

import java.io.IOException;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;

/**
 * Data for the tests: an election, tokens signed with its key and ballots with the
 * right format. Only {@link #validBallot} creates real proofs, because they are slow.
 */
public final class SampleBallots {

    public static final ElectionConfig CONFIG = config("demo-2026");
    public static final List<String> OPTIONS = CONFIG.options().stream().map(BallotOption::id).toList();
    public static final KeyPair TOKEN_KEY = newKey();

    private static final SecureRandom RANDOM = new SecureRandom();

    public static final BigInteger ELECTION_KEY = randomElement();

    private SampleBallots() {
    }

    public static ElectionConfig config(String electionId) {
        List<ElectoralList> lists = List.of(
                new ElectoralList("lista-a", "Lista A", List.of(new Candidate("rossi", "Rossi"))),
                new ElectoralList("lista-b", "Lista B", List.of()));
        return new ElectionConfig(electionId, "Consiglio di Dipartimento", List.of("DEI"), lists, 3,
                Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_WITH_PREFERENCE");
    }

    /** The sample election as the ballot box saves it. */
    public static StoredElection election(ElectionPhase phase) {
        return new StoredElection(CONFIG, TOKEN_KEY.getPublic().getEncoded(), ELECTION_KEY, phase);
    }

    public static BallotSubmission submission() {
        return new BallotSubmission(ballot(), token());
    }

    /** A ballot with real proofs, which can be sent only with this token. */
    public static EncryptedBallot validBallot(VotingToken token) {
        return new BallotEncryptor(CONFIG.electionId(), OPTIONS, ELECTION_KEY).encrypt("lista-a:rossi", token.value());
    }

    /** A new ballot, different from the previous ones, for the sample election. */
    public static EncryptedBallot ballot() {
        return ballot(CONFIG.electionId(), OPTIONS);
    }

    public static EncryptedBallot ballot(String electionId, List<String> optionIds) {
        return new EncryptedBallot(electionId, optionIds.stream()
                .map(id -> selection(id, randomElement()))
                .toList(), new SumProof(BigInteger.ONE, BigInteger.ONE));
    }

    public static EncryptedSelection selection(String optionId, BigInteger c2) {
        BigInteger one = BigInteger.ONE;
        return new EncryptedSelection(optionId, new ElGamalCiphertext(randomElement(), c2),
                new BinaryProof(one, one, one, one));
    }

    public static VotingToken token() {
        return token(TOKEN_KEY);
    }

    /** A new token. Its signature is the one that the browser obtains from the blind signature. */
    public static VotingToken token(KeyPair key) {
        byte[] value = new byte[VotingToken.VALUE_BYTES];
        RANDOM.nextBytes(value);
        try {
            PSSSigner signer = new PSSSigner(new RSAEngine(), new SHA384Digest(), 48);
            signer.init(true, PrivateKeyFactory.createKey(key.getPrivate().getEncoded()));
            signer.update(value, 0, value.length);
            return new VotingToken(value, signer.generateSignature());
        } catch (IOException | CryptoException e) {
            throw new IllegalStateException(e);
        }
    }

    public static KeyPair newKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(3072);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BigInteger randomElement() {
        return GroupParameters.G.modPow(new BigInteger(255, RANDOM), GroupParameters.P);
    }
}
