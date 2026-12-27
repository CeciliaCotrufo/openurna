package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.SenderKeys;
import it.poliba.openurna.core.bulletin.client.ComponentCertificates;

import javax.net.ssl.SSLContext;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.HashMap;
import java.util.Map;

/**
 * Public keys that check the signatures of the entries. They come from a folder with
 * {@code ca.crt} and {@code <name>.sign.crt} of every component, never from the board itself:
 * a certificate is accepted only if our authority gave it to that component.
 */
public final class SigningKeys implements SenderKeys {

    private static final String BOARD = "bulletin-board";

    private final ComponentCertificates certificates;
    private final Map<String, PublicKey> keys = new HashMap<>();

    public SigningKeys(Path folder) {
        this.certificates = new ComponentCertificates(folder);
    }

    /** @throws VerificationStoppedException if {@code ca.crt} is missing or not valid */
    SSLContext tls() {
        try {
            return certificates.readerSslContext();
        } catch (RuntimeException e) {
            throw new VerificationStoppedException("ca.crt manca o non è valido");
        }
    }

    PublicKey boardKey() {
        return keyOf(BOARD);
    }

    /** @throws VerificationStoppedException if the certificate is missing or not valid */
    @Override
    public PublicKey keyOf(String component) {
        return keys.computeIfAbsent(component, this::load);
    }

    private PublicKey load(String component) {
        try {
            return certificates.signingCertificate(component).getPublicKey();
        } catch (RuntimeException e) {
            throw new VerificationStoppedException("il certificato di " + component + " manca o non è valido");
        }
    }
}
