package it.poliba.openurna.core;

import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.crypto.ElectionPublicKeys;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single access point of a process to the public keys of the elections (Singleton pattern): each
 * key is read and checked once, then every component uses the same object. In the servers it is
 * a Spring bean, injected where it is needed; the verifier calls {@link #getInstance()}.
 * <p>
 * It holds only public data written in CONFIG: the private keys never pass from here. It is unique
 * in one process, not in the whole system, so what the replicas share stays in their database.
 */
public final class CryptoContext {

    private final Map<ConfigKeys, ElectionPublicKeys> elections = new ConcurrentHashMap<>();

    private CryptoContext() {
    }

    /** Java loads this class only at the first use and only once, even with many threads. */
    private static final class Holder {
        private static final CryptoContext INSTANCE = new CryptoContext();
    }

    public static CryptoContext getInstance() {
        return Holder.INSTANCE;
    }

    public ElectionPublicKeys keysOf(ConfigPayload config) {
        return keysOf(config.tokenKey(), config.electionKey());
    }

    /**
     * @param tokenKey    public key of the voting tokens (X.509 encoding)
     * @param electionKey public key that encrypts the ballots
     * @throws IllegalArgumentException if the token key is not valid
     */
    public ElectionPublicKeys keysOf(byte[] tokenKey, BigInteger electionKey) {
        return elections.computeIfAbsent(new ConfigKeys(ByteBuffer.wrap(tokenKey.clone()), electionKey),
                keys -> ElectionPublicKeys.of(tokenKey, electionKey));
    }

    /** The keys identify the election: with other keys it is another one, even with the same name. */
    private record ConfigKeys(ByteBuffer tokenKey, BigInteger electionKey) {
    }
}
