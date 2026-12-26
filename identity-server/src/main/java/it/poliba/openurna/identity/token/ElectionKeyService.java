package it.poliba.openurna.identity.token;

import java.security.KeyPair;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;

/**
 * Keeps the RSA key that signs the voting tokens of the election (RF4).
 * <p>
 * Each election has its own key, so a token is not valid for another one. The
 * key is created at the first start and stored in {@code identity-db}: the
 * private part is encrypted (AES-256-GCM) with a password kept outside the
 * database.
 */
@Service
public class ElectionKeyService {

    private static final int MIN_PASSWORD_LENGTH = 32;

    private final JdbcClient jdbc;
    private final String electionId;
    private final byte[] publicKey;
    private final BlindSigner signer;

    public ElectionKeyService(
            JdbcClient jdbc,
            @Value("${openurna.election.id}") String electionId,
            @Value("${openurna.token.key-password}") String password) {
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "TOKEN_KEY_PASSWORD must have at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        this.jdbc = jdbc;
        this.electionId = electionId;
        StoredKey stored = loadOrCreate(password);
        this.publicKey = stored.publicKey();
        this.signer = new BlindSigner(decrypt(stored, password));
    }

    /**
     * @return the public key in X.509 format, used by the browser to blind and by the ballot box to verify
     * @throws UnknownElectionException if the election does not exist
     */
    public byte[] publicKey(String requestedElection) {
        checkElection(requestedElection);
        return publicKey.clone();
    }

    /**
     * @return the signer that holds the private key of the election
     * @throws UnknownElectionException if the election does not exist
     */
    BlindSigner signer(String requestedElection) {
        checkElection(requestedElection);
        return signer;
    }

    private void checkElection(String requestedElection) {
        if (!electionId.equals(requestedElection)) {
            throw new UnknownElectionException(requestedElection);
        }
    }

    private StoredKey loadOrCreate(String password) {
        boolean missing = jdbc.sql("SELECT 1 FROM election_key WHERE election_id = :id")
                .param("id", electionId)
                .query(Integer.class)
                .optional()
                .isEmpty();
        if (missing) {
            create(password);
        }
        return jdbc.sql("SELECT public_key, encrypted_private_key, salt FROM election_key WHERE election_id = :id")
                .param("id", electionId)
                .query(StoredKey.class)
                .single();
    }

    private void create(String password) {
        KeyPair keyPair = BlindSigner.generateKeyPair();
        String salt = KeyGenerators.string().generateKey();
        // ON CONFLICT: if another instance created the key first, that one is used
        jdbc.sql("""
                INSERT INTO election_key (election_id, public_key, encrypted_private_key, salt)
                VALUES (:id, :publicKey, :privateKey, :salt)
                ON CONFLICT DO NOTHING
                """)
                .param("id", electionId)
                .param("publicKey", keyPair.getPublic().getEncoded())
                .param("privateKey", encryptor(password, salt).encrypt(keyPair.getPrivate().getEncoded()))
                .param("salt", salt)
                .update();
    }

    private static byte[] decrypt(StoredKey stored, String password) {
        try {
            return encryptor(password, stored.salt()).decrypt(stored.encryptedPrivateKey());
        } catch (IllegalStateException e) {
            throw new IllegalStateException(
                    "The election key cannot be decrypted: TOKEN_KEY_PASSWORD has changed", e);
        }
    }

    private static BytesEncryptor encryptor(String password, String salt) {
        return Encryptors.stronger(password, salt);
    }

    private record StoredKey(byte[] publicKey, byte[] encryptedPrivateKey, String salt) {
    }
}
