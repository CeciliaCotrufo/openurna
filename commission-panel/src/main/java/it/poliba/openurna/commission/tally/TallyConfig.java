package it.poliba.openurna.commission.tally;

import it.poliba.openurna.core.crypto.PartialDecryptionVerifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TallyConfig {

    /** Without this check a dishonest scrutineer could change the totals. */
    @Bean
    DecryptionProofCheck decryptionProofCheck() {
        return PartialDecryptionVerifier::isValid;
    }
}
