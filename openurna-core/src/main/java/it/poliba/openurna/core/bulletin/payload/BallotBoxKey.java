package it.poliba.openurna.core.bulletin.payload;

import java.util.Objects;

/**
 * Public key that checks the receipts signed by one replica of the ballot box.
 *
 * @param name       name of the component, for example {@code ballot-box-1}
 * @param signingKey ECDSA P-256 key (X.509 encoding)
 */
public record BallotBoxKey(String name, byte[] signingKey) {

    public BallotBoxKey {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(signingKey, "signingKey");
    }
}
