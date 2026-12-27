package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Result of the key generation on this node.
 *
 * @param publicData  what everybody can read
 * @param secretShare share of the private key of the election: it never leaves this node (RNF1)
 */
public record KeyShare(DkgPublicPayload publicData, BigInteger secretShare) {

    public KeyShare {
        Objects.requireNonNull(publicData, "publicData");
        Objects.requireNonNull(secretShare, "secretShare");
    }

    /** The share must not end up in the logs. */
    @Override
    public String toString() {
        return "KeyShare[" + publicData.electionId() + "]";
    }
}