package it.poliba.openurna.ballotbox;

import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Base64;

/**
 * Signs the receipts with the key of this replica (RF5): ECDSA P-256 on "RECEIPT", the
 * election and the hash of the ballot, one on each line. The signature is in the P1363
 * format (r and s one after the other), the only one that browsers can check.
 */
@Component
public class ReceiptSigner {

    private final String name;
    private final PrivateKey key;

    /** Without certificates, only in the local tests, the receipts are not signed. */
    @Autowired
    public ReceiptSigner(@Value("${openurna.board.certificates}") String certificatesFolder) {
        if (certificatesFolder.isBlank()) {
            this.name = null;
            this.key = null;
        } else {
            ComponentCertificates certificates = new ComponentCertificates(Path.of(certificatesFolder));
            this.name = certificates.signerName();
            this.key = certificates.signingKey();
        }
    }

    ReceiptSigner(String name, PrivateKey key) {
        this.name = name;
        this.key = key;
    }

    Receipt receipt(String electionId, String ballotHash) {
        return new Receipt(electionId, ballotHash, name, key == null ? null : sign(electionId, ballotHash));
    }

    private String sign(String electionId, String ballotHash) {
        try {
            Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
            signature.initSign(key);
            signature.update(("RECEIPT\n" + electionId + "\n" + ballotHash).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("The receipt cannot be signed", e);
        }
    }
}
