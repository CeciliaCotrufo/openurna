package it.poliba.openurna.scrutineer.decryption;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Password of the person who runs this node, asked at every confirmation. */
class ScrutineerPassword {

    private static final long WRONG_PASSWORD_MILLIS = 1000;

    private final byte[] password;

    ScrutineerPassword(String password) {
        if (password.isBlank()) {
            throw new IllegalArgumentException("The password of the scrutineer is missing");
        }
        this.password = password.getBytes(StandardCharsets.UTF_8);
    }

    /** One attempt at a time, and a wrong one takes a second: guessing the password is too slow. */
    synchronized boolean matches(String attempt) throws InterruptedException {
        boolean correct = attempt != null
                && MessageDigest.isEqual(password, attempt.getBytes(StandardCharsets.UTF_8));
        if (!correct) {
            Thread.sleep(WRONG_PASSWORD_MILLIS);
        }
        return correct;
    }
}
