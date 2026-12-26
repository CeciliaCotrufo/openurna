package it.poliba.openurna.commission.tally;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TallyConfig {

    /**
     * Provisional: the proofs are not checked yet, so a dishonest scrutineer could change the
     * totals. To be replaced with the verification in openurna-core before a real election.
     */
    @Bean
    DecryptionProofCheck decryptionProofCheck() {
        return (partial, scrutineer, totals) -> true;
    }
}
