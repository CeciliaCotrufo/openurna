package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.crypto.Hashes;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Keeps the key shares of this node in its own volume, one file for each election. The files are
 * encrypted with the password of the node (PBKDF2 and AES-GCM): who copies them cannot decrypt.
 */
public final class KeyShareStore {

    private static final int SALT_BYTES = 16;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BITS = 256;
    private static final int ITERATIONS = 600_000;

    private final Path folder;
    private final String password;
    private final SecureRandom random = new SecureRandom();

    public KeyShareStore(Path folder, String password) {
        if (password.isBlank()) {
            throw new IllegalArgumentException("The password of the key shares is missing");
        }
        this.folder = folder;
        this.password = password;
    }

    public boolean contains(String electionId) {
        return Files.exists(file(electionId));
    }

    /** Writes a new file and then renames it, so a crash never leaves half a share. */
    void save(KeyShare share) {
        byte[] salt = randomBytes(SALT_BYTES);
        byte[] nonce = randomBytes(NONCE_BYTES);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, salt, nonce).doFinal(BulletinJson.write(share));
            Path file = file(share.publicData().electionId());
            Files.createDirectories(folder);
            Path temporary = Files.createTempFile(folder, "share", ".tmp");
            Files.write(temporary, ByteBuffer.allocate(salt.length + nonce.length + encrypted.length)
                    .put(salt).put(nonce).put(encrypted).array());
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("The key share cannot be encrypted", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @throws IllegalStateException if the password is wrong or the file was changed */
    public KeyShare load(String electionId) {
        try {
            byte[] content = Files.readAllBytes(file(electionId));
            int start = SALT_BYTES + NONCE_BYTES;
            byte[] salt = Arrays.copyOfRange(content, 0, SALT_BYTES);
            byte[] nonce = Arrays.copyOfRange(content, SALT_BYTES, start);
            byte[] json = cipher(Cipher.DECRYPT_MODE, salt, nonce).doFinal(content, start, content.length - start);
            return BulletinJson.read(json, KeyShare.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("The key share cannot be read: wrong password or changed file", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void delete(String electionId) {
        try {
            Files.deleteIfExists(file(electionId));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The name comes from a hash, so an electionId can never point outside the folder. */
    private Path file(String electionId) {
        return folder.resolve(Hashes.sha256Hex(electionId.getBytes(StandardCharsets.UTF_8)) + ".share");
    }

    private Cipher cipher(int mode, byte[] salt, byte[] nonce) throws GeneralSecurityException {
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS))
                .getEncoded();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
        return cipher;
    }

    private byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }
}