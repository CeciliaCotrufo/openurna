package it.poliba.openurna.scrutineer.decryption;

import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.crypto.TokenSignature;
import it.poliba.openurna.scrutineer.dkg.KeyShareStore;
import it.poliba.openurna.scrutineer.replica.BoardCopy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;

/** Objects used for the tally. */
@Configuration
class DecryptionConfig {

    @Bean
    DecryptionService decryptionService(@Value("${openurna.scrutineer.index}") int index, BoardCopy copy,
                                        KeyShareStore keys, BulletinBoard board) {
        return new DecryptionService(index, copy,
                electionId -> keys.contains(electionId) ? Optional.of(keys.load(electionId)) : Optional.empty(),
                board, TokenSignature::isValid);
    }

    @Bean
    ScrutineerPassword scrutineerPassword(@Value("${openurna.scrutineer.password}") String password) {
        return new ScrutineerPassword(password);
    }
}
