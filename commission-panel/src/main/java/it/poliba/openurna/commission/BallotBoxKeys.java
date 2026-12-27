package it.poliba.openurna.commission;

import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import it.poliba.openurna.core.bulletin.payload.BallotBoxKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/**
 * Public keys of the ballot boxes, read from their certificates: the panel has no network in
 * common with them. Written in CONFIG, they let the browser check the receipts (RF5).
 */
@Component
public class BallotBoxKeys {

    private final List<String> names;
    private final String certificatesFolder;

    public BallotBoxKeys(@Value("${openurna.ballot-boxes}") List<String> names,
                         @Value("${openurna.board.certificates}") String certificatesFolder) {
        this.names = names;
        this.certificatesFolder = certificatesFolder;
    }

    /** One key for each replica, or null in the local tests without certificates. */
    public List<BallotBoxKey> read() {
        if (certificatesFolder.isBlank()) {
            return null;
        }
        ComponentCertificates certificates = new ComponentCertificates(Path.of(certificatesFolder));
        return names.stream()
                .map(name -> new BallotBoxKey(name, certificates.signingCertificate(name).getPublicKey().getEncoded()))
                .toList();
    }
}
