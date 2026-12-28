package it.poliba.openurna.scrutineer.decryption;

import it.poliba.openurna.core.CryptoContext;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.scrutineer.dkg.KeyShareStore;
import it.poliba.openurna.scrutineer.replica.BoardCopy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;

/** Objects used for the tally. */
@Configuration
class DecryptionConfig {

    /** The only instance of the process (Singleton pattern). */
    @Bean
    CryptoContext cryptoContext() {
        return CryptoContext.getInstance();
    }

    @Bean
    DecryptionService decryptionService(@Value("${openurna.scrutineer.index}") int index, BoardCopy copy,
                                        KeyShareStore keys, BulletinBoard board,
                                        CryptoContext crypto) {
        return new DecryptionService(index, copy,
                electionId -> keys.contains(electionId) ? Optional.of(keys.load(electionId)) : Optional.empty(),
                board, (token, config) -> crypto.keysOf(config).hasSigned(token));
    }

    @Bean
    ScrutineerPassword scrutineerPassword(@Value("${openurna.scrutineer.password}") String password) {
        return new ScrutineerPassword(password);
    }
}
